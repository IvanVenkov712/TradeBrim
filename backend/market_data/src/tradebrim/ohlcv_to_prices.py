import yfinance as yf
import pandas as pd
import config.yaml_config as yc

data = yf.download(
    tickers=yc.config["csv"]["yfinance"]["tickers"],
    interval=yc.config["csv"]["yfinance"]["interval"],
    period=yc.config["csv"]["yfinance"]["period"],
    group_by="ticker",
)

for

if data is None:
    print("Error loading data")

data["AAPL"].to_csv(
    yc.config["csv"]["path"], index=True
)

