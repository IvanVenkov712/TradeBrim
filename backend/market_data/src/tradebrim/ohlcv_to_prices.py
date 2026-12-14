import yfinance as yf

from config.yaml_config import config

csv_config = config["csv"]
data = yf.download(
    **csv_config["yfinance"],
)

prices = data["Close"].melt(
    var_name="ticker",
    value_name="price",
    ignore_index=False,
).rename_axis("timestamp").sort_values(by=["timestamp", "ticker"])
prices.to_csv(csv_config["path"])
