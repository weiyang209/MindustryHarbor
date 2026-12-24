"""In-container CLI loopback. No provider credentials, socket mounts or outside network."""

import base64
import ctypes
import gzip
import io
import json
import sys
from http.server import BaseHTTPRequestHandler, HTTPServer

MAX = 32 * 1024 * 1024


def decode(raw, encoding):
    if encoding == "gzip":
        with gzip.GzipFile(fileobj=io.BytesIO(raw)) as f:
            raw = f.read(MAX + 1)
    elif encoding == "zstd":
        lib = ctypes.CDLL("libzstd.so.1")
        lib.ZSTD_decompress.restype = ctypes.c_size_t
        lib.ZSTD_decompress.argtypes = [ctypes.c_void_p, ctypes.c_size_t, ctypes.c_char_p, ctypes.c_size_t]
        dst = ctypes.create_string_buffer(MAX)
        size = lib.ZSTD_decompress(dst, MAX, raw, len(raw))
        if size > MAX:
            raise ValueError
        raw = dst.raw[:size]
    elif encoding not in (None, "identity"):
        raise ValueError
    if len(raw) > MAX:
        raise ValueError
    return raw


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *args):
        pass

    def do_GET(self):
        self.send_error(426)

    def do_POST(self):
        self.close_connection = True
        try:
            size = int(self.headers.get("Content-Length", "0"))
            if not 0 < size <= MAX or self.headers.get("Transfer-Encoding"):
                raise ValueError
            raw = self.rfile.read(size)
            if len(raw) != size:
                raise ValueError
            raw = decode(raw, self.headers.get("Content-Encoding"))
        except (OSError, ValueError, EOFError):
            self.send_error(400)
            return
        print(
            json.dumps(
                {
                    "path": self.path,
                    "body": base64.b64encode(raw).decode(),
                    "version": self.headers.get("anthropic-version"),
                    "beta": self.headers.get("anthropic-beta"),
                }
            ),
            flush=True,
        )
        started = False
        while True:
            answer = sys.stdin.buffer.readline()
            if not answer or answer == b"FAIL\n":
                if not started:
                    self.send_error(400)
                return
            if not started:
                self.send_response(200)
                self.send_header("Content-Type", "text/event-stream")
                self.send_header("Connection", "close")
                self.end_headers()
                started = True
            if answer == b"WAIT\n":
                self.wfile.write(b": waiting\n\n")
                self.wfile.flush()
                continue
            self.wfile.write(base64.b64decode(answer.strip(), validate=True))
            return


if __name__ == "__main__":
    with HTTPServer(("127.0.0.1", 8241), Handler) as server:
        print("READY", flush=True)
        server.serve_forever()
