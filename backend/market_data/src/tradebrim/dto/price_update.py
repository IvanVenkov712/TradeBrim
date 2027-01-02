from datetime import datetime

from pydantic import BaseModel
from sqlalchemy import String, UniqueConstraint
from sqlalchemy.orm import Mapped, mapped_column

class PriceUpdate(BaseModel):
    asset: str
    price: float
    timestamp: datetime

