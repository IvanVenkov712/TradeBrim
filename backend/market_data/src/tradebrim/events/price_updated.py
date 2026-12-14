from datetime import datetime
from decimal import Decimal

from pydantic import BaseModel, PositiveFloat


class PriceUpdatedEvent(BaseModel):
    asset: str
    price: Decimal
    timestamp: datetime