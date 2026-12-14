from dataclasses import dataclass
from datetime import datetime
from pydantic import BaseModel

class PriceUpdated(BaseModel):
    asset: str
    price: float
    timestamp: datetime