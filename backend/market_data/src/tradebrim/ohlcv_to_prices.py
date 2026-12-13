import yfinance as yf
import pandas as pd
import config.yaml_config as yc

data = yf.download(
    tickers=yc.config["csv"]["yfinance"]["assets"],
    interval=yc.config["csv"]["yfinance"]["interval"],
    period=yc.config["csv"]["yfinance"]["period"],
)

data.to_csv(
    yc.config["csv"]["yfinance"]["tickers"], index=False
)

