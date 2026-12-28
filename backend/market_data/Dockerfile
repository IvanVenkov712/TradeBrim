FROM python:3.13-slim

WORKDIR /app

ENV PYTHONPATH=/app/src \
    PYTHONUNBUFFERED=1 \
    PYTHONDONTWRITEBYTECODE=1

COPY requirements.txt ./
RUN python -m pip install --no-cache-dir -r requirements.txt

COPY src/ ./src/
COPY config/application.yml ./config/application.yml
COPY data/prices.csv ./data/prices.csv

USER 10001:10001

CMD ["python", "-m", "tradebrim.main"]
