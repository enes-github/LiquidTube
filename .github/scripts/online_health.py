"""Online health check: tries every web page and service the app depends on, then reads the server's own
deep check (which tries YouTube, lyrics, radio, mail and the rest from the server, where YouTube answers).
Prints a Markdown table, writes the failed names to online-failed.txt, and exits 1 if anything failed.

Usage: python3 online_health.py liquidtube|liquidsurf
"""
import json
import sys
import time
import urllib.error
import urllib.request

APP = sys.argv[1] if len(sys.argv) > 1 else "liquidtube"
SITE = "https://yilansoft.com"
API = f"{SITE}/liquidtube/webplayer/api/v1"
ACCOUNTS = f"{SITE}/yilansoft/api/v1"
UA = {"User-Agent": "yilansoft-health-check (GitHub Actions)", "X-LiquidTube": "1"}

# (group, name, url, what to expect)
COMMON = [
    ("Server", "API is up", f"{API}/health", {"json": "ok"}),
    ("Server", "Accounts API is up", f"{ACCOUNTS}/health", {"json": "ok"}),
    ("Server", "Backgrounds catalogue", f"{API}/backgrounds", {"contains": "["}),
    ("Server", "Account page", f"{SITE}/accounts", {"contains": "<html"}),
    ("Server", "Private data needs an account", f"{API}/friends", {"status": [401]}),
]
LIQUIDTUBE = [
    ("Website", "LiquidTube page", f"{SITE}/liquidtube", {"contains": "LiquidTube"}),
    ("Website", "Gallery", f"{SITE}/liquidtube/gallery", {"contains": "gallery"}),
    ("Website", "FAQ", f"{SITE}/liquidtube/faq", {"contains": "<html"}),
    ("Website", "Changelog", f"{SITE}/liquidtube/changelog", {"contains": "<html"}),
    ("Website", "Download link points at the newest APK", f"{SITE}/liquidtube/download", {"redirect": "github.com/enes-github/LiquidTube/releases/download/"}),
    ("Website", "App links (party and share links open the app)", f"{SITE}/.well-known/assetlinks.json", {"contains": "com.enes.liquidtube"}),
    ("Web player", "Web player loads", f"{SITE}/liquidtube/webplayer/", {"contains": "<div id=\"root\""}),
    ("Web player", "Search", f"{API}/search?q=coldplay", {"json": "songs"}),
    ("Web player", "Home feed", f"{API}/home", {"json": "shelves"}),
    ("Radio", "Live stations", f"{API}/stations/live?limit=3", {"json": "stations"}),
    ("Radio", "On Air stations", f"{API}/stations/onair", {"json": "stations"}),
]
SURF_FEEDS = [
    "https://news.google.com/rss?hl=en-US&gl=US&ceid=US:en",
    "https://news.google.com/rss?hl=tr&gl=TR&ceid=TR:tr",
    "https://feeds.bbci.co.uk/news/rss.xml",
    "https://feeds.bbci.co.uk/turkce/rss.xml",
    "https://feeds.bbci.co.uk/mundo/rss.xml",
    "https://rss.dw.com/rdf/rss-en-all",
    "https://rss.dw.com/rdf/rss-de-all",
    "https://www.tagesschau.de/index~rss2.xml",
    "https://www.hurriyet.com.tr/rss/anasayfa",
    "https://www.sabah.com.tr/rss/anasayfa.xml",
]
LIQUIDSURF = [
    ("Website", "LiquidSurf page", f"{SITE}/liquidsurf", {"contains": "LiquidSurf"}),
    ("Website", "Gallery", f"{SITE}/liquidsurf/gallery", {"contains": "gallery"}),
    ("Website", "FAQ", f"{SITE}/liquidsurf/faq", {"contains": "<html"}),
    ("Website", "Changelog", f"{SITE}/liquidsurf/changelog", {"contains": "<html"}),
    ("Website", "Download link points at the newest APK", f"{SITE}/liquidsurf/download", {"redirect": "github.com/enes-github/LiquidSurf/releases/download/"}),
    ("Website", "Desktop download list", f"{SITE}/liquidsurf/desktop.json", {"contains": "{"}),
    ("Desktop", "Update server answers (sign-in needed)", f"{ACCOUNTS}/updates/liquidsurf/windows", {"status": [200, 204, 401, 403, 404]}),
] + [("Start page news", url.split("/")[2], url, {"contains": "<"}) for url in SURF_FEEDS]


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def fetch(url, follow=True):
    opener = urllib.request.build_opener() if follow else urllib.request.build_opener(NoRedirect)
    req = urllib.request.Request(url, headers=UA)
    try:
        with opener.open(req, timeout=40) as res:
            return res.status, dict(res.headers), res.read(400_000).decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        return e.code, dict(e.headers), e.read(20_000).decode("utf-8", "replace")


def check(url, expect):
    if "redirect" in expect:
        status, headers, _ = fetch(url, follow=False)
        where = headers.get("Location") or headers.get("location") or ""
        if status not in (301, 302, 303, 307, 308):
            raise Exception(f"HTTP {status}, expected a redirect")
        if expect["redirect"] not in where:
            raise Exception(f"goes to {where[:120]}")
        return where.rsplit("/", 1)[-1]
    status, _, body = fetch(url)
    if "status" in expect:
        if status not in expect["status"]:
            raise Exception(f"HTTP {status}")
        return f"HTTP {status}"
    if status != 200:
        raise Exception(f"HTTP {status}")
    if "json" in expect:
        data = json.loads(body)
        if expect["json"] not in data:
            raise Exception(f"no '{expect['json']}' in the answer")
        value = data[expect["json"]]
        if isinstance(value, list) and not value:
            raise Exception(f"'{expect['json']}' is empty")
        return f"{len(value)} items" if isinstance(value, list) else "ok"
    if expect["contains"].lower() not in body.lower():
        # An unrouted address answers 200 with a placeholder, so the content is what counts.
        raise Exception(f"the page doesn't contain {expect['contains']!r}")
    return "ok"


rows, failed = [], []
for group, name, url, expect in COMMON + (LIQUIDSURF if APP == "liquidsurf" else LIQUIDTUBE):
    started = time.time()
    try:
        detail = check(url, expect)
        rows.append((group, name, True, detail, time.time() - started))
    except Exception as e:  # noqa: BLE001 - every failure is reported, none stops the run
        rows.append((group, name, False, str(e)[:200], time.time() - started))
        failed.append(name)

# The server's own look at the services behind it.
try:
    status, _, body = fetch(f"{API}/health/deep")
    deep = json.loads(body)
    for c in deep["checks"]:
        rows.append((c["group"], c["name"], c["ok"], c["detail"], c["ms"] / 1000))
        if not c["ok"]:
            failed.append(c["name"])
except Exception as e:  # noqa: BLE001
    rows.append(("Server", "Deep health check", False, str(e)[:200], 0))
    failed.append("Deep health check")

print("| | Group | Check | Result | Time |\n|---|---|---|---|---|")
for group, name, ok, detail, seconds in rows:
    print(f"| {'✅' if ok else '❌'} | {group} | {name} | {detail.replace('|', '/')} | {seconds:.1f} s |")
open("online-failed.txt", "w").write(", ".join(failed))
sys.exit(1 if failed else 0)
