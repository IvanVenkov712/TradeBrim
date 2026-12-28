import os
from pathlib import Path

import yaml

ROOT_DIR = Path(__file__).resolve().parents[2]

CONFIG_DIR = Path(
    os.environ.get("CONFIG_DIR", ROOT_DIR / "config")
)

if not CONFIG_DIR.is_absolute():
    CONFIG_DIR = ROOT_DIR / CONFIG_DIR

CONFIG_DIR = CONFIG_DIR.resolve()

with open(CONFIG_DIR / "application.yml", encoding="utf-8") as file:
    config = yaml.safe_load(file)

if bootstrap_servers := os.environ.get("KAFKA_BOOTSTRAP_SERVERS"):
    config["kafka"]["url"] = bootstrap_servers
