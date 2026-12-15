from faststream import FastStream
from faststream.kafka import KafkaBroker

from tradebrim.events.price_updated import PriceUpdatedEvent
from tradebrim.config import config

broker = KafkaBroker(config["kafka"]["url"])
app = FastStream(broker)

@broker.subscriber("market-data")
def handle_market_data(event: PriceUpdatedEvent):
    print(event.model_dump_json())