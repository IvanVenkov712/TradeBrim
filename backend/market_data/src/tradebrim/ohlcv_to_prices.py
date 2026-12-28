import yfinance as yf

from tradebrim.config import ROOT_DIR, config

csv_config = config["csv"]
data = yf.download(
    **csv_config["yfinance"],
)

prices = data["Close"].melt(
    var_name="ticker",
    value_name="price",
    ignore_index=False,
).rename_axis("timestamp").sort_values(by=["timestamp", "ticker"])
prices = prices.dropna(subset=["price"])
prices.to_csv(ROOT_DIR / csv_config["path"])
