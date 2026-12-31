"""Serve the bundled UI and one read-only Android route over loopback."""
import http.client
import mimetypes
import re
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

ROOT = Path(__file__).resolve().parent / "dist"
HOST = "127.0.0.1"

class Dashboard(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def reply(self, status, body=b"", content="text/plain"):
        self.send_response(status)
        self.send_header("Content-Type", content)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Content-Security-Policy", "default-src 'self'; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        host = f"{HOST}:{self.server.server_port}"
        if self.headers.get("Host") != host or self.headers.get("Origin", "http://" + host) != "http://" + host:
            return self.reply(403)
        if self.path == "/v1/export.json":
            auth = self.headers.get("Authorization", "")
            if not re.fullmatch(r"Bearer [A-Za-z0-9_-]{43}", auth):
                return self.reply(401)
            client = http.client.HTTPConnection(HOST, 8765, timeout=6)
            try:
                client.request("GET", self.path, headers={"Authorization": auth})
                response = client.getresponse()
                if response.status != 200:
                    return self.reply(401 if response.status == 401 else 502)
                data = response.read(2000001)
                if len(data)>2000000:
                    return self.reply(502)
                return self.reply(200, data, "application/json")
            except (OSError, http.client.HTTPException):
                return self.reply(502)
            finally:
                client.close()
        if self.path == "/":
            file = ROOT / "index.html"
        elif re.fullmatch(r"/assets/[a-zA-Z0-9_-]+\.(js|css)", self.path):
            file = ROOT / self.path[1:]
        else:
            return self.reply(404)
        if not file.is_file():
            return self.reply(404)
        self.reply(200, file.read_bytes(), "text/javascript" if file.suffix == ".js" else mimetypes.guess_type(file.name)[0])

if __name__ == "__main__":
    with ThreadingHTTPServer((HOST, 8865), Dashboard) as server:
        print("Open http://127.0.0.1:8865/ on this computer. Ctrl+C to stop.")
        server.serve_forever()
