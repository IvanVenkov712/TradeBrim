from dataclasses import dataclass
from datetime import datetime


@dataclass(frozen=True)
class PriceUpdated:
    asset: str
    price: float
    timestamp: datetime