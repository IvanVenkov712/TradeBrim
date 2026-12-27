import asyncio
import csv
from datetime import datetime, timezone
from decimal import Decimal

from faststream import FastStream
from faststream.kafka import KafkaBroker
import yfinance as yf

from tradebrim.events.price_updated import PriceUpdatedEvent
from tradebrim.config import ROOT_DIR, config

broker = KafkaBroker(config["kafka"]["url"])
app = FastStream(broker)

async def publish_price_updated(event: PriceUpdatedEvent):
    await broker.publish(
        event,
        topic="market-data",
        key=event.asset.encode("utf-8"),
    )

async def csv_loop():
    csv_config = config["csv"]
    replay_multiplier = csv_config["replay-speed"]
    if replay_multiplier <= 0:
        raise ValueError("csv.replay-multiplier must be positive")

    previous_timestamp = None
    csv_path = ROOT_DIR / csv_config["path"]
    with csv_path.open(encoding="utf-8", newline="") as file:
        for row in csv.DictReader(file):
            timestamp = datetime.fromisoformat(row["timestamp"])
            if previous_timestamp is not None:
                delta = (timestamp - previous_timestamp).total_seconds()
                await asyncio.sleep(delta / replay_multiplier)

            await publish_price_updated(
                PriceUpdatedEvent(
                    asset=row["ticker"],
                    price=Decimal(row["price"]),
                    timestamp=timestamp,
                )
            )
            previous_timestamp = timestamp

async def on_price_published(message):
    symbol = message["id"]
    price = message["price"]
    timestamp = int(message["time"])
    dt = datetime.fromtimestamp(int(timestamp) / 1000, tz=timezone.utc)
    event = PriceUpdatedEvent(
        asset=symbol,
        price=price,
        timestamp=dt,
    )
    await publish_price_updated(event)

async def yf_streaming_loop():
    async with yf.AsyncWebSocket() as ws:
        await ws.subscribe(config["csv"]["yfinance"]["tickers"])
        await ws.listen(on_price_published)

async def main():
    source = config["source"]
    async with broker:
        if source == "csv":
            await csv_loop()
        elif source == "yf_websocket":
            await yf_streaming_loop()

if __name__ == "__main__":
    asyncio.run(main())
