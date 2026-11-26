#!/usr/bin/env python3
"""Sajikan dist/ lewat host kerja (default port 12000) agar APK bisa diunduh dari HP.

Hanya isi dist/ yang diekspos; keystore.properties, source, dan keystore tidak.
"""
import http.server
import os
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent / "dist"
PORT = int(os.environ.get("PORT", "12000"))
APK_MIME = "application/vnd.android.package-archive"


class Handler(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=str(ROOT), **kwargs)

    def guess_type(self, path):
        if str(path).endswith(".apk"):
            return APK_MIME
        return super().guess_type(path)

    def end_headers(self):
        self.send_header("X-Content-Type-Options", "nosniff")
        super().end_headers()


if __name__ == "__main__":
    with http.server.ThreadingHTTPServer(("0.0.0.0", PORT), Handler) as httpd:
        print(f"serving {ROOT} on 0.0.0.0:{PORT}", flush=True)
        httpd.serve_forever()
