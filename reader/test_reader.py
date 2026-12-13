import gzip
import io
import json
import unittest
from unittest.mock import patch
from PIL import Image
import server

class ReaderTest(unittest.TestCase):
    def test_allowed_sites(self):
        for url in ('http://example.com','https://user@example.com','https://example.com:80/',
                    'https://other.com/', 'https://example.com@other.com/', 'file:///foo'):
            with self.assertRaises(ValueError):
                server.checked(url)
        self.assertEqual('https://example.com/path',server.checked('https://example.com/path#frag'))

    def test_reading(self):
        page = b'<title>Sample</title><script>bad</script><p>Hello <a href="/next">Next</a><img src="/pic.png" alt="Image">'
        out = io.BytesIO()
        Image.new('RGB', (1440,960), 'green').save(out,'PNG')
        def fake(url, picture=False):
            return url, out.getvalue() if picture else page, 'utf-8'
        with patch('server.fetch',side_effect=fake) as fetch:
            for mode in (0,1,2,3):
                fetch.reset_mock()
                body = json.loads(gzip.decompress(server.render('https://example.com/',mode)))
                self.assertEqual(body['title'],'Sample')
                self.assertIn(['a','https://example.com/next','Next'],body['items'])
                self.assertNotIn(['t','bad'],body['items'])
                if mode:
                    last = body['items'][-1]
                    self.assertEqual(last[0], 'i')
                    img = Image.open(io.BytesIO(server.base64.b64decode(last[1])))
                    self.assertEqual(img.width,(0,240,560,1280)[mode])
                else:
                    self.assertEqual(fetch.call_count,1)
                    self.assertEqual(body['items'][-1],['t','Image'])
    def test_invalid_mode(self):
        with self.assertRaises(ValueError):
            server.render('https://example.com',-1)
