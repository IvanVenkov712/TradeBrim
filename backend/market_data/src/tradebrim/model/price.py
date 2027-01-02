from datetime import datetime

from sqlalchemy import String, UniqueConstraint
from sqlalchemy.orm import Mapped, mapped_column

from tradebrim.model.base import Base


class Price(Base):
    __tablename__ = "price_history"

    id: Mapped[int] = mapped_column(primary_key=True, auto_increment=True)
    asset: Mapped[str] = mapped_column(String(64), nullable=False)
    timestamp: Mapped[datetime] = mapped_column(nullable=False)
    price: Mapped[float] = mapped_column(nullable=False)

    __table_args__ = (
        UniqueConstraint("asset", "timestamp"),
    )

class LatestPrice(Base):
    __tablename__ = "latest_prices"

    id: Mapped[int] = mapped_column(primary_key=True, auto_increment=True)
    asset: Mapped[str] = mapped_column(String(64), nullable=False, unique=True)
    price: Mapped[float] = mapped_column(nullable=False)

