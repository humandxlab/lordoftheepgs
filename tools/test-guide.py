#!/usr/bin/env python3
"""Writes test.m3u and test.xml for the emulator check: public HLS test streams plus a TV Guide
around the current time. Usage: test-guide.py <out dir>"""
import datetime as dt
import os
import sys
from xml.sax.saxutils import escape

out = sys.argv[1]
os.makedirs(out, exist_ok=True)
# Public test streams published for player testing.
channels = [
    ("t1", "101", "Big Buck Bunny", "Movies", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"),
    ("t2", "102", "Bipbop", "Sports", "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_ts/master.m3u8"),
    ("t3", "103", "Tears of Steel", "Movies", "https://test-streams.mux.dev/tos_ismc/main.m3u8"),
    ("t4", "104", "Live Demo", "News", "https://demo.unified-streaming.com/k8s/live/stable/univision.isml/.m3u8"),
]
titles = ["Morning Report", "City Desk", "Late Edition", "The Panel", "Weather Watch", "Headlines", "Feature Hour", "Night Desk"]
with open(os.path.join(out, "test.m3u"), "w") as f:
    f.write("#EXTM3U\n")
    for cid, num, name, group, url in channels:
        f.write(f'#EXTINF:-1 tvg-id="{cid}" tvg-chno="{num}" tvg-name="{name}" group-title="{group}",{name}\n{url}\n')
now = dt.datetime.now(dt.timezone.utc).replace(second=0, microsecond=0)
start = now.replace(minute=0) - dt.timedelta(hours=3)
fmt = lambda t: t.strftime("%Y%m%d%H%M%S +0000")
with open(os.path.join(out, "test.xml"), "w") as f:
    f.write('<?xml version="1.0" encoding="UTF-8"?>\n<tv>\n')
    for cid, num, name, _, _ in channels:
        f.write(f'  <channel id="{cid}"><display-name>{escape(name)}</display-name></channel>\n')
    for i, (cid, _, name, _, _) in enumerate(channels):
        t = start
        k = i
        while t < now + dt.timedelta(hours=12):
            length = dt.timedelta(minutes=(30, 60, 30, 90)[k % 4])
            title = titles[k % len(titles)]
            f.write(f'  <programme start="{fmt(t)}" stop="{fmt(t + length)}" channel="{cid}"><title>{escape(title)}</title>'
                    f'<desc>{escape(title)} on {escape(name)}: a test listing for checking the TV Guide.</desc></programme>\n')
            t += length
            k += 1
    f.write("</tv>\n")
print("wrote", out)
