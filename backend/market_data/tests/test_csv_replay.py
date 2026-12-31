import asyncio
from datetime import datetime, timedelta, timezone
from io import StringIO
from pathlib import Path
from unittest import IsolatedAsyncioTestCase
from unittest.mock import patch

from tradebrim import main


class CsvReplayTest(IsolatedAsyncioTestCase):
    async def test_csv_timestamp_modes(self):
        startup = datetime(2027, 1, 1, tzinfo=timezone.utc)
        original = datetime(2025, 6, 10, 14, tzinfo=timezone.utc)
        for enabled, start, expected in (
            (False, None, original),
            (True, None, startup),
            (True, "2027-01-02T02:00:00+02:00", startup + timedelta(days=1)),
        ):
            with self.subTest(enabled=enabled, start=start):
                rows = StringIO(
                    "timestamp,ticker,price\n"
                    "2025-06-10T14:00:00Z,AAPL,100\n"
                    "2025-06-10T14:00:00Z,AMZN,200\n"
                    "2025-06-10T14:00:06Z,AAPL,101\n"
                )
                settings = {"shift-timestamps": enabled, "replay-speed": 2}
                if start:
                    settings["start-timestamp"] = start
                with (
                    patch.dict(main.config["csv"], settings),
                    patch.object(Path, "open", return_value=rows),
                    patch.object(main, "publish_price_updated") as publish,
                    patch.object(asyncio, "sleep") as sleep,
                ):
                    await main.csv_loop(startup)

                timestamps = [call.args[0].timestamp for call in publish.await_args_list]
                self.assertEqual(timestamps, [expected, expected, expected + timedelta(seconds=6)])
                sleep.assert_awaited_with(3)

    async def test_invalid_price_preserves_gap_between_valid_events(self):
        for price in ("", "abc", "NaN", "Infinity", "0", "-1"):
            with self.subTest(price=price):
                rows = StringIO(
                    "timestamp,ticker,price\n"
                    "2026-12-07T14:30:00Z,AAPL,100\n"
                    f"2026-12-07T14:30:10Z,AMZN,{price}\n"
                    "2026-12-07T14:30:30Z,MSFT,110\n"
                )
                with (
                    patch.dict(main.config["csv"], {"replay-speed": 10}),
                    patch.object(Path, "open", return_value=rows),
                    patch.object(main, "publish_price_updated") as publish,
                    patch.object(asyncio, "sleep") as sleep,
                    self.assertLogs(main.logger, level="WARNING") as logs,
                ):
                    await main.csv_loop()

                assets = [call.args[0].asset for call in publish.await_args_list]
                self.assertEqual(assets, ["AAPL", "MSFT"])
                sleep.assert_awaited_once_with(3)
                self.assertEqual(len(logs.output), 1)
                self.assertIn("line 3 for AMZN", logs.output[0])
