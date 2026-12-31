"""Validate packaged compatibility data or a single proposed observation. Python 3.10+."""
import json
from pathlib import Path
import re
import sys
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[1] / "devices"
HARDWARE = {"wifi", "telephony", "supportsLTE", "supports5G", "dualSim"}
METRICS = {"lteRsrp", "lteRsrq", "lteRssnr", "nrRsrp", "nrRsrq", "exposesSINR"}
UNKNOWN_ONLY = {"supports5GSA", "supports5GNSA", "bandSelection"}
ALL = HARDWARE | METRICS | UNKNOWN_ONLY | {"esim"}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def unique(pairs):
    data = dict(pairs)
    require(len(data) == len(pairs), "duplicate JSON key")
    return data


def label(value):
    return (isinstance(value, str) and 1 <= len(value) <= 80 and value[0].isalnum()
            and all(c.isalnum() or c in " ._()+/-" for c in value)
            and not re.search(r"\d{12}", value))


def report(item):
    require(isinstance(item, dict) and set(item) == {
        "schemaVersion", "manufacturer", "model", "androidVersion", "apiLevel", "features"
    }, "unexpected or missing fields")
    require(type(item["schemaVersion"]) is int and item["schemaVersion"] == 1, "schema version")
    require(label(item["manufacturer"]) and label(item["model"]), "invalid device label")
    version = item["androidVersion"]
    require(version is None or type(version) is int and 10 <= version <= 99, "Android major")
    require(type(item["apiLevel"]) is int and 29 <= item["apiLevel"] <= 99, "API level")
    features = item["features"]
    require(isinstance(features, dict) and set(features) == ALL, "unexpected or missing feature")
    for feature, value in features.items():
        allowed = ["UNKNOWN"]
        if feature in HARDWARE or feature == "esim":
            allowed.append("DECLARED")
        if feature in HARDWARE or feature in METRICS:
            allowed.append("OBSERVED")
        require(value in allowed, f"invalid evidence for {feature}")
    for radio, keys in [("supportsLTE", {"lteRsrp", "lteRsrq", "lteRssnr"}),
                        ("supports5G", {"nrRsrp", "nrRsrq", "exposesSINR"})]:
        if any(features[key] == "OBSERVED" for key in keys):
            require(features[radio] == features["telephony"] == "OBSERVED", "inconsistent radio evidence")


def read(path):
    require(not path.is_symlink() and path.is_file() and path.stat().st_size <= 8192, "invalid report file")
    item = json.loads(path.read_text(encoding="utf-8"), object_pairs_hook=unique)
    report(item)
    return item


def catalog():
    require(all(p.name in {"specifications.json", "reports"} and not p.is_symlink()
                for p in ROOT.iterdir()), "unexpected packaged asset")
    specs = json.loads((ROOT / "specifications.json").read_text(encoding="utf-8"), object_pairs_hook=unique)
    require(isinstance(specs, list) and specs, "missing specifications")
    seen = set()
    for item in specs:
        require(set(item) == {"manufacturer", "model", "region", "source", "features"}, "spec fields")
        key = tuple(item[k] for k in ["manufacturer", "model", "region"])
        require(all(map(label, key)) and key not in seen, "duplicate or invalid specification")
        seen.add(key)
        source = urlparse(item["source"])
        require(source.scheme == "https" and source.hostname and not source.username, "source URL")
        features = item["features"]
        require(isinstance(features, dict) and features and set(features) <= ALL - METRICS, "spec features")
        require(all(v in ["LISTED", "UNSUPPORTED"] for v in features.values()), "spec evidence")
    reports = set()
    for path in sorted((ROOT / "reports").glob("*")):
        require(re.fullmatch(r"[a-z0-9][a-z0-9-]{0,90}\.json", path.name), "use model-apiNN.json filenames")
        item = read(path)
        fingerprint = json.dumps(item, sort_keys=True)
        require(fingerprint not in reports, "duplicate report")
        reports.add(fingerprint)
    print(f"Validated {len(specs)} specifications and {len(reports)} observations")


if __name__ == "__main__":
    if sys.argv[1:]:
        for filename in sys.argv[1:]:
            read(Path(filename))
            print("Report structure passed. Review labels manually before publishing.")
    else:
        catalog()
