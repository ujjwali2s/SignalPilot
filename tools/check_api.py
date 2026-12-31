"""Read-only smoke test for a foreground SignalPilot instance. Python 3.10+, websockets 16."""
import csv
import getpass
import http.client
import io
import json

from websockets.exceptions import InvalidStatus
from websockets.sync.client import connect


def check(token, port=8765):
    auth = {"Authorization": f"Bearer {token}"}

    def get(path, headers=None, expected=200):
        client = http.client.HTTPConnection("127.0.0.1", port, timeout=15)
        try:
            client.request("GET", "/v1/" + path, headers=headers or {})
            reply = client.getresponse()
            assert reply.status == expected, (path, reply.status)
            return reply.read().decode()
        finally:
            client.close()

    for path in ("live", "events", "tests", "export.json", "export.csv"):
        get(path, expected=401)
    get("live", {"Authorization": "Bearer invalid"}, 401)
    live = json.loads(get("live", auth))
    assert live["kind"] == "sample" and "operator" not in live
    radio_fields = {"dataType", "displayBase", "displayHint", "radioMode", "aggregation", "bandwidthsKhz"}
    assert radio_fields <= live.keys()
    assert live["radioMode"] in {"LTE", "NR", "NSA", "UNKNOWN", "CONFLICT"}
    assert live["aggregation"] in {"LTE_CA", "MULTIPLE", "UNKNOWN"}
    assert not ({"subscription", "subscriptionId", "imei", "imsi"} & live.keys())
    events = json.loads(get("events", auth))
    tests = json.loads(get("tests", auth))
    assert isinstance(events, list) and isinstance(tests, list)
    exported = json.loads(get("export.json", auth))
    rows = list(csv.DictReader(io.StringIO(get("export.csv", auth))))
    assert exported and rows and set(exported[0]) <= set(rows[0])
    assert radio_fields <= rows[0].keys() and radio_fields <= exported[0].keys()
    print(f"REST passed · {len(events)} events · {len(tests)} tests · {len(rows)} CSV rows")

    url = f"ws://127.0.0.1:{port}/v1/stream"
    try:
        with connect(url, proxy=None):
            raise AssertionError("Anonymous stream accepted")
    except InvalidStatus as error:
        assert error.response.status_code == 401
    with connect(url, additional_headers=auth, proxy=None) as stream:
        first, second = (json.loads(stream.recv(timeout=20)) for _ in range(2))
        assert first["timeMs"] < second["timeMs"]
        assert radio_fields <= first.keys() and radio_fields <= second.keys()
    print("WebSocket authentication and live updates passed")


if __name__ == "__main__":
    check(getpass.getpass("Session token: ").strip())
