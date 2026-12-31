import http.client
import threading
import unittest
from unittest.mock import patch
from serve import Dashboard, ThreadingHTTPServer, HOST

class TestDashboard(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server = ThreadingHTTPServer((HOST, 0), Dashboard)
        threading.Thread(target=cls.server.serve_forever, daemon=True).start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()

    def status(self, path, **headers):
        conn = http.client.HTTPConnection(HOST, self.server.server_port, timeout=5)
        try:
            conn.request("GET", path, headers=headers)
            return conn.getresponse().status
        finally:
            conn.close()

    def test_static(self):
        self.assertEqual(self.status("/"), 200)
        for path in ["/../serve.py", "/assets/../../serve.py", "/v1/live", "/v1/export.json?token=bad"]:
            self.assertEqual(self.status(path), 404)

    def test_proxy_sends_only_authorized_export(self):
        real_client = http.client.HTTPConnection
        def forwarded(host, port, timeout):
            if port != 8765:
                return real_client(host, port, timeout=timeout)
            self.assertEqual(host, HOST)
            return upstream

        from unittest.mock import MagicMock
        upstream = MagicMock()
        result = upstream.getresponse.return_value
        result.status = 200
        result.read.return_value = b"[]"
        auth = "Bearer " + "a" * 43
        with patch("serve.http.client.HTTPConnection", side_effect=forwarded):
            self.assertEqual(self.status("/v1/export.json", Authorization=auth), 200)
            upstream.request.assert_called_once_with("GET", "/v1/export.json", headers={"Authorization": auth})
            result.status = 302
            self.assertEqual(self.status("/v1/export.json", Authorization=auth), 502)
            result.status = 401
            self.assertEqual(self.status("/v1/export.json", Authorization=auth), 401)

    def test_local_only(self):
        self.assertEqual(self.status("/", Host="external.invalid"), 403)
        self.assertEqual(self.status("/v1/export.json", Origin="https://external.invalid"), 403)
        self.assertEqual(self.status("/v1/export.json"), 401)
        self.assertEqual(self.status("/v1/export.json", Authorization="Bearer wrong"), 401)
