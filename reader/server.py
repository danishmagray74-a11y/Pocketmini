"""Small, allowlisted HTTPS-to-reader service for Pocket Mini."""
import argparse
import base64
import gzip
from html.parser import HTMLParser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from io import BytesIO
import json
import os
import ssl
from threading import BoundedSemaphore
from urllib.parse import urljoin, urlsplit, urlunsplit
from urllib.request import build_opener, HTTPRedirectHandler, Request

from PIL import Image, ImageOps

ALLOWED = {h.strip().lower() for h in os.getenv("POCKET_HOSTS", "example.com,en.wikipedia.org,upload.wikimedia.org,news.ycombinator.com").split(",") if h.strip()}
MAX_SOURCE = 2_000_000
Image.MAX_IMAGE_PIXELS = 9_000_000
GATE = BoundedSemaphore(4)


def checked(url):
    parts = urlsplit(url)
    if (parts.scheme != 'https' or parts.netloc.lower() not in ALLOWED
            or parts.hostname != parts.netloc.lower() or len(url) > 8192
            or any(ord(ch) < 33 or ch == '\\' for ch in url)):
        raise ValueError("Only configured public HTTPS hosts are permitted")
    return urlunsplit((parts.scheme, parts.netloc, parts.path or '/', parts.query, ''))


class Redirects(HTTPRedirectHandler):
    max_redirections = 4

    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return super().redirect_request(req, fp, code, msg, headers, checked(newurl))


def fetch(url, picture=False):
    req = Request(checked(url), headers={"User-Agent": "PocketMiniReader/1.0",
                                        "Accept-Encoding": "identity"})
    with build_opener(Redirects).open(req, timeout=5) as res:
        mime = res.headers.get_content_type()
        if not (mime.startswith("image/") if picture else mime in ("text/html", "application/xhtml+xml")):
            raise ValueError("Unexpected content type")
        data = res.read(MAX_SOURCE + 1)
        if len(data) > MAX_SOURCE:
            raise ValueError("Source exceeds cap")
        return checked(res.url), data, res.headers.get_content_charset() or 'utf-8'


class Article(HTMLParser):
    invisible = {'style', 'script', 'template', 'svg', 'noscript', 'iframe', 'canvas'}
    paragraph = {'h1','h2','h3','h4','h5','p','li','br','tr','blockquote','pre','hr','div'}

    def __init__(self, base):
        super().__init__()
        self.base = base
        self.items = []
        self.skip = 0
        self.in_title = False
        self.title = ''
        self.link = ''

    def handle_starttag(self, tag, attrs):
        if tag in self.invisible:
            self.skip += 1
        if self.skip:
            return
        attr = dict(attrs)
        if tag == 'title':
            self.in_title = True
        elif tag in self.paragraph and self.items and self.items[-1][0] != 'p':
            self.items.append(['p', ''])
        elif tag == 'a':
            self.link = urljoin(self.base, attr.get('href') or '')
        elif tag == 'img' and attr.get('src'):
            self.items.append(['img', urljoin(self.base, attr['src']), attr.get('alt') or ''])

    def handle_endtag(self, tag):
        if tag in self.invisible:
            self.skip = max(self.skip - 1, 0)
        if tag == 'title':
            self.in_title = False
        elif tag == 'a':
            self.link = ''

    def handle_data(self, data):
        if self.skip:
            return
        text = ' '.join(data.split())
        if self.in_title:
            self.title += text
        elif text:
            if self.link.startswith(('https://', 'http://')):
                self.items.append(['a', self.link, text])
            else:
                self.items.append(['t', text])


def shrink(data, quality):
    with Image.open(BytesIO(data), formats=['JPEG', 'PNG', 'WEBP', 'GIF']) as img:
        if img.width * img.height > Image.MAX_IMAGE_PIXELS:
            raise ValueError("Image too large")
        width, q = {1: (240, 30), 2: (560, 62), 3: (1280, 86)}[quality]
        img.thumbnail((width, width * 2))
        out = BytesIO()
        ImageOps.exif_transpose(img).convert('RGB').save(out, 'JPEG', quality=q, optimize=True)
        return base64.b64encode(out.getvalue()).decode('ascii')


def render(url, quality):
    if type(quality) is not int or quality not in range(4):
        raise ValueError("Bad quality")
    base, data, charset = fetch(url)
    article = Article(base)
    article.feed(data.decode(charset, 'replace'))
    article.close()
    original = len(data)
    items = []
    budget = 2_000_000
    attempts = 0
    for item in article.items[:12000]:
        if item[0] == 'img':
            alt = item[2]
            if quality and attempts < 6:
                attempts += 1
                try:
                    _, data, _ = fetch(item[1], True)
                    original += len(data)
                    b64 = shrink(data, quality)
                    if len(b64) <= budget:
                        items.append(['i', b64])
                        budget -= len(b64)
                        continue
                except (OSError, ValueError, Image.DecompressionBombError):
                    pass
            item = ['t', alt] if alt else None
        if item:
            items.append(item)
    body = json.dumps({'title': article.title[:512] or urlsplit(base).hostname,
                       'original': original, 'items': items}, separators=(',', ':'), ensure_ascii=False).encode()
    if len(body) > 5_000_000:
        raise ValueError('Output too large')
    return gzip.compress(body, compresslevel=6)


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass  # No URL logs or analytics.

    def do_POST(self):
        if self.path != '/read':
            self.send_error(404)
            return
        if not GATE.acquire(blocking=False):
            self.send_error(503)
            return
        try:
            self.connection.settimeout(12)
            count = int(self.headers.get('Content-Length', '0'))
            if not 0 < count < 16384 or self.headers.get_content_type() != 'application/json':
                raise ValueError()
            args = json.loads(self.rfile.read(count))
            blob = render(args['url'], args['quality'])
        except (ValueError, TypeError, KeyError, LookupError, AttributeError):
            self.send_error(400, "Unsupported request or website")
            return
        except OSError:
            self.send_error(502, "Website unavailable")
            return
        finally:
            GATE.release()
        self.send_response(200)
        self.send_header('Cache-Control', 'no-store')
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Encoding', 'gzip')
        self.send_header('Content-Length', str(len(blob)))
        self.end_headers()
        self.wfile.write(blob)


if __name__ == '__main__':
    p = argparse.ArgumentParser()
    p.add_argument('--port', type=int, default=8787)
    p.add_argument('--bind', default='127.0.0.1')
    p.add_argument('--cert')
    p.add_argument('--key')
    args = p.parse_args()
    if bool(args.cert) != bool(args.key) or (not args.cert and args.bind != '127.0.0.1'):
        p.error("Supply both --cert and --key for HTTPS. Plain HTTP is loopback only.")
    httpd = ThreadingHTTPServer((args.bind, args.port), Handler)
    if args.cert:
        ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        ctx.minimum_version = ssl.TLSVersion.TLSv1_2
        ctx.load_cert_chain(args.cert, args.key)
        httpd.socket = ctx.wrap_socket(httpd.socket, server_side=True)
    httpd.serve_forever()
