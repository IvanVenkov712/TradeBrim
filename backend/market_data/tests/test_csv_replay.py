import asyncio
from io import StringIO
from pathlib import Path
from unittest import IsolatedAsyncioTestCase
from unittest.mock import patch

from tradebrim import main


class CsvReplayTest(IsolatedAsyncioTestCase):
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
