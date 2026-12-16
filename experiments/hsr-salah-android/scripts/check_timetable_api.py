#!/usr/bin/env python3
"""Verify the free calendar endpoint and protect against unsafe HTTP redirects."""
import json
import re
from datetime import datetime
from urllib.error import HTTPError
from urllib.parse import urlencode, urljoin, urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener
from zoneinfo import ZoneInfo

HOST = "api.aladhan.com"
PRAYERS = ("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")

class SafeRedirects(HTTPRedirectHandler):
    def __init__(self):
        self.count = 0

    def redirect_request(self, req, fp, code, msg, headers, newurl):
        destination = urlsplit(urljoin(req.full_url, newurl))
        if destination.scheme != "https" or destination.hostname != HOST or destination.port not in (None, 443):
            raise ValueError("Rejected unsafe calendar redirect")
        self.count += 1
        if self.count > 3:
            raise ValueError("Too many calendar redirects")
        return super().redirect_request(req, fp, code, msg, headers, destination.geturl())

today = datetime.now(ZoneInfo("Asia/Kolkata"))
query = urlencode({
    "latitude": "12.912", "longitude": "77.639",
    "month": today.month, "year": today.year,
    "method": 1, "school": 1, "timezonestring": "Asia/Kolkata",
})
redirects = SafeRedirects()
request = Request(f"https://{HOST}/v1/calendar?{query}", headers={
    "Accept": "application/json", "User-Agent": "HSR-Salah-CI/1.1.1"})
try:
    with build_opener(redirects).open(request, timeout=25) as response:
        assert response.status == 200
        body = response.read(512_001)
        assert len(body) <= 512_000, "Calendar response exceeds limit"
except HTTPError as exc:
    raise RuntimeError(f"Timetable API HTTP {exc.code}") from exc
calendar = json.loads(body)
assert calendar.get("code") == 200, "Calendar API error"
valid = set()
for day in calendar["data"]:
    date = datetime.strptime(day["date"]["gregorian"]["date"], "%d-%m-%Y")
    if (date.year, date.month) != (today.year, today.month):
        continue
    minutes = []
    for prayer in PRAYERS:
        match = re.match(r"^([01]\d|2[0-3]):[0-5]\d", day["timings"][prayer])
        if not match:
            break
        hour, minute = map(int, match.group().split(":"))
        minutes.append(60 * hour + minute)
    if len(minutes) == 5 and all(x < y for x, y in zip(minutes, minutes[1:])):
        valid.add(date.date())
assert len(valid) >= 25, f"Only {len(valid)} valid days"
print(f"API smoke test passed: {len(valid)} valid days, {redirects.count} redirects, {today:%Y-%m}")
