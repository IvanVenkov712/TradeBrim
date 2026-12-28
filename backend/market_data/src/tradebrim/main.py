import asyncio
import csv
import logging
from datetime import datetime, timezone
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


async def csv_loop():
    csv_config = config["csv"]
    replay_multiplier = csv_config["replay-speed"]
    if replay_multiplier <= 0:
        raise ValueError("csv.replay-speed must be positive")

    previous_timestamp = None
    csv_path = ROOT_DIR / csv_config["path"]
    with csv_path.open(encoding="utf-8", newline="") as file:
        reader = csv.DictReader(file)
        while True:
            try:
                row = next(reader)
            except StopIteration:
                break
            except csv.Error as exc:
                logger.warning("Skipping malformed CSV near line %d: %s", reader.line_num, exc)
                continue
            event = parse_update(row, csv_line=reader.line_num)
            if event is None:
                continue
            if previous_timestamp is not None:
                delta = (event.timestamp - previous_timestamp).total_seconds()
                await asyncio.sleep(delta / replay_multiplier)

            await publish_price_updated(event)
            previous_timestamp = event.timestamp


async def on_price_published(message):
    event = parse_update(message)
    if event is not None:
        await publish_price_updated(event)

async def yf_streaming_loop():
    async with yf.AsyncWebSocket() as ws:
        await ws.subscribe(config["csv"]["yfinance"]["tickers"])
        await ws.listen(on_price_published)

async def run_feed(feed):
    source = config["source"]
    try:
        async with broker:
            feed["status"] = "running"
            if source == "csv":
                await csv_loop()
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
