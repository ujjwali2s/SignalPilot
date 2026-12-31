import json
from pathlib import Path
import tempfile
import unittest

from check_devices import ALL, read, report


class ReportChecks(unittest.TestCase):
    def setUp(self):
        self.device = dict(schemaVersion=1, manufacturer="Example", model="X1", androidVersion=16,
                           apiLevel=36, features=dict.fromkeys(ALL, "UNKNOWN"))

    def test_valid(self):
        self.device["features"].update(telephony="OBSERVED", supports5G="OBSERVED", exposesSINR="OBSERVED")
        report(self.device)

    def test_unexpected_fields(self):
        with self.assertRaises(ValueError):
            report(dict(self.device, operator="private"))
        with self.assertRaises(ValueError):
            report(dict(self.device, model="123456789012345"))

    def test_unverified_claim(self):
        for key, value in [("supports5GSA", "OBSERVED"), ("dualSim", "LISTED"), ("exposesSINR", "OBSERVED")]:
            with self.subTest(key=key), self.assertRaises(ValueError):
                report(dict(self.device, features={**self.device["features"], key: value}))

    def test_duplicate_key_and_size(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "device.json"
            for text in ['{"model":"X1",' + json.dumps(self.device)[1:], " " * 8193]:
                path.write_text(text, encoding="utf-8")
                with self.assertRaises(ValueError):
                    read(path)
