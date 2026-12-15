import asyncio
import csv
from datetime import datetime, timezone
from decimal import Decimal

from faststream import FastStream
from faststream.kafka import KafkaBroker
import yfinance as yf

from tradebrim.events.price_updated import PriceUpdatedEvent
from tradebrim.config.yaml_config import config

broker = KafkaBroker(config["kafka"]["url"])
app = FastStream(broker)

@broker.subscriber("market-data")
def handle_market_data(event: PriceUpdatedEvent):
    print(event.model_dump_json())