# Optional reader service

Pocket Mini works directly without this server. Reader mode is an opt-in path for **public, read-only HTTPS pages** on a small host allowlist. The server can see complete source addresses and query strings. Use an operator you trust. Avoid personal, password-reset, sign-in, account and payment links.

The client sends a JSON POST to the configured HTTPS endpoint, such as `https://reader.your-domain.example/read`, with the page URL and quality number. No browser cookies, session headers or form data are forwarded. The server retrieves a fresh HTML document, strips active content, emits text and absolute links, optionally resizes up to six images to JPEG and sends a gzip-compressed JSON response. The app escapes the data, renders a restricted reader document with JavaScript and network access disabled, and shows a Reader title. A link requests another page. Page → Open direct loads the original URL normally.

## Setup

Use Python 3.11 or newer. In this directory, create an isolated environment and run the unit tests.

```sh
python3 -m venv .venv
. .venv/bin/activate
python -m pip install -r requirements.txt
python -m unittest -v
python server.py
```

The default listener is HTTP on 127.0.0.1 port 8787 for local development and reverse proxy use. An example local health check follows.

```sh
curl -fsS --compressed -H 'Content-Type: application/json' \
  --data '{"url":"https://example.com/","quality":0}' \
  http://127.0.0.1:8787/read
```

For Android use, expose only `/read` through a trusted HTTPS reverse proxy on a private network. Alternatively supply a valid full chain and matching key with the built-in TLS listener. Use an actual DNS name covered by the certificate.

```sh
POCKET_HOSTS=example.com,news.ycombinator.com,en.wikipedia.org,upload.wikimedia.org \
  python server.py --bind 0.0.0.0 --port 8787 --cert /path/fullchain.pem --key /path/privkey.pem
```

Choose **Menu → Tools → Settings → Reader proxy** and enter the full URL including the port if needed and the /read path. New HTTPS addresses use the service. Existing direct pages stay direct until opened again from the address field. HTTP remains direct. Disable the same switch to return to ordinary browsing. No endpoint or server is provided or selected by default.

## Scope and deployment

- The four sample hosts in the command above are the default exact allowlist. Use only public domains you control or trust, including all expected redirect and image hosts. Redirects are rechecked. Non-HTTPS targets and custom upstream ports are rejected.
- Limit access to your own devices with a firewall or VPN. The sample service has no user authentication, tenancy, persistent cache or billing controls. It is intended for personal use. Keep the runtime and Pillow updated, restrict egress to public destinations and use a production reverse proxy with connection limits before any wider deployment.
- Quality 0 omits images. Levels 1, 2 and 3 use maximum widths of 240, 560 and 1280 pixels and JPEG qualities of 30, 62 and 86. Even level 3 is a bounded rendition in reader mode.
- Each source response is limited to 2 MB. At most 12,000 tokens are considered. Clients enforce additional size and time limits. Unsupported encodings, heavy pages, inaccessible assets, script-generated sites or sites requiring cookies can yield incomplete results or errors.
- Reader source counts only downloaded upstream bodies. Reader transfer counts compressed JSON bytes before local expansion. Neither represents a full interactive browser session or includes headers. The service can increase transfer size for small or already optimized content.
