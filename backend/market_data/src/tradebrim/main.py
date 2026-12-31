import asyncio
import csv
import logging
from collections.abc import Iterator
from datetime import datetime, timedelta, timezone
from decimal import Decimal, InvalidOperation

from aiohttp import web
from tradebrim.routes import record, routes
from faststream.kafka import KafkaBroker
import yfinance as yf

from tradebrim.events.price_updated import PriceUpdatedEvent
from tradebrim.config import ROOT_DIR, config

logger = logging.getLogger(__name__)
broker = KafkaBroker(config["kafka"]["url"])

async def publish_price_updated(event: PriceUpdatedEvent):
    await broker.publish(
        event,
        topic="market-data",
        key=event.asset.encode("utf-8"),
    )
    record(event)


def csv_timestamp(row: dict) -> datetime:
    if None in row:
        raise ValueError("extra CSV fields")
    timestamp = datetime.fromisoformat(row["timestamp"])
    if timestamp.tzinfo is None:
        raise ValueError("missing timezone")
    return timestamp


def yahoo_timestamp(message: dict) -> datetime:
    milliseconds = message["time"]
    if isinstance(milliseconds, bool) or not isinstance(milliseconds, (int, str)):
        raise ValueError("expected integer milliseconds")
    return datetime.fromtimestamp(int(milliseconds) / 1000, tz=timezone.utc)


def parse_update(data, *, csv_line: int | None = None) -> PriceUpdatedEvent | None:
    symbol = None
    try:
        if not isinstance(data, dict):
            raise ValueError("expected a record")
        is_csv = csv_line is not None
        symbol = data.get("ticker" if is_csv else "id")
        if not isinstance(symbol, str) or not symbol.strip() or "\x00" in symbol or len(symbol) > 255:
            raise ValueError("invalid asset")

        price = Decimal(str(data["price"]))
        if not price.is_finite() or price <= 0:
            raise ValueError("expected a finite positive price")

        timestamp = csv_timestamp(data) if is_csv else yahoo_timestamp(data)
        return PriceUpdatedEvent(asset=symbol, price=price, timestamp=timestamp)
    except (KeyError, TypeError, ValueError, InvalidOperation, OverflowError, OSError) as exc:
        source = f"CSV line {csv_line}" if csv_line is not None else "Yahoo Finance"
        logger.warning("Skipping invalid price update at %s for %s: %s", source, symbol, exc)
        return None


def replay_start(csv_config: dict, service_started_at: datetime) -> datetime | None:
    if not csv_config.get("shift-timestamps", False):
        return None

    start = csv_config.get("start-timestamp")
    if start is None:
        return service_started_at
    if isinstance(start, str):
        start = datetime.fromisoformat(start)
    if not isinstance(start, datetime) or start.tzinfo is None:
        raise ValueError("csv.start-timestamp must include a timezone")
    return start


def csv_events(reader: csv.DictReader) -> Iterator[PriceUpdatedEvent]:
    while True:
        try:
            row = next(reader)
        except StopIteration:
            return
        except csv.Error as exc:
            logger.warning("Skipping malformed CSV near line %d: %s", reader.line_num, exc)
            continue

        event = parse_update(row, csv_line=reader.line_num)
        if event is not None:
            yield event


async def csv_loop(service_started_at: datetime | None = None):
    csv_config = config["csv"]
    start = replay_start(csv_config, service_started_at or datetime.now(timezone.utc))

    replay_speed = csv_config["replay-speed"]
    if replay_speed <= 0:
        raise ValueError("csv.replay-speed must be positive")

    csv_path = ROOT_DIR / csv_config["path"]
    with csv_path.open(encoding="utf-8", newline="") as file:
        previous_timestamp = None
        offset = timedelta(0)
        for event in csv_events(csv.DictReader(file)):
            if previous_timestamp is None:
                if start is not None:
                    offset = start - event.timestamp
            else:
                gap = event.timestamp - previous_timestamp
                await asyncio.sleep(gap.total_seconds() / replay_speed)

            previous_timestamp = event.timestamp
            if start is not None:
                event.timestamp += offset
            await publish_price_updated(event)


async def on_price_published(message):
    event = parse_update(message)
    if event is not None:
        await publish_price_updated(event)

async def yf_streaming_loop():
    async with yf.AsyncWebSocket() as ws:
        await ws.subscribe(config["csv"]["yfinance"]["tickers"])
        await ws.listen(on_price_published)

async def run_feed(feed):
    service_started_at = datetime.now(timezone.utc)
    source = config["source"]
    try:
        async with broker:
            feed["status"] = "running"
            if source == "csv":
                await csv_loop(service_started_at)
                feed["status"] = "completed"
            elif source == "yf_websocket":
                await yf_streaming_loop()
                feed["status"] = "disconnected"
            else:
                raise ValueError("Unknown price source")
    except Exception:
        feed["status"] = "failed"
        logger.exception("Price feed stopped")


async def feed_lifecycle(app):
    task = asyncio.create_task(run_feed(app["feed"]))
    try:
        yield
    finally:
        task.cancel()
        await asyncio.gather(task, return_exceptions=True)


app = web.Application()
app["feed"] = {"status": "starting"}
app.add_routes(routes)
app.cleanup_ctx.append(feed_lifecycle)

if __name__ == "__main__":
    web.run_app(app, host="0.0.0.0", port=8085)
