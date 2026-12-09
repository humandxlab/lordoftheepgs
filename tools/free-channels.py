#!/usr/bin/env python3
"""Rebuilds app/src/main/assets/free-channels.m3u from a Free channel check result (probe.json on
the free-probe branch): only streams that answered, with guide ids from the public guides that
list them. Edit PICK to change the lineup. Usage: free-channels.py <probe.json> <out.m3u>"""
import json, sys
# (name in the Free-TV list, group shown in MatriArch TV, guide id or None)
PICK = [
    ("BBC News", "News", "BBC.News.ie"), ("Al Jazeera", "News", "AlJazeera.au"), ("NBC News NOW", "News", "plex.tv.NBC.News.NOW.plex"),
    ("ABC News Live", "News", None), ("CBS News", "News", None), ("DW", "News", None), ("Scripps News", "News", "plex.tv.Scripps.News.plex"),
    ("USA Today", "News", "plex.tv.USA.TODAY.plex"), ("LiveNOW from FOX", "News", None), ("CGTN", "News", "CGTN.au"),
    ("NHK World Japan", "News", "NHKWorld-Japan.au"), ("TRT World", "News", "TRT.World.uk"), ("Global News", "News", None),
    ("Bloomberg TV+", "Business", "plex.tv.Bloomberg.TV.plex"), ("Bloomberg Television (US)", "Business", "Bloomberg.ie"),
    ("Yahoo! Finance", "Business", "plex.tv.Yahoo.Finance.plex"), ("Cheddar", "Business", "plex.tv.Cheddar.plex"),
    ("AccuWeather NOW", "Weather", "plex.tv.AccuWeather.NOW.plex"), ("WeatherNation", "Weather", None),
    ("Heartland", "Entertainment", "plex.tv.Heartland.plex"), ("BBC Food", "Entertainment", "plex.tv.BBC.Food.plex"),
    ("Court TV", "Entertainment", "plex.tv.Court.TV.plex"), ("Drybar Comedy", "Comedy", None), ("Retro TV", "Classic TV", None),
    ("The Asylum", "Movies", "plex.tv.The.Asylum.plex"), ("Action Hollywood Movies", "Movies", "plex.tv.Action.Hollywood.Movies.plex"),
    ("Pluto TV Action", "Movies", None), ("Pluto TV Comedy", "Movies", None), ("Pluto TV Drama", "Movies", None),
    ("Classic Movies", "Movies", None), ("80s Rewind", "Movies", None), ("Pluto TV Westerns", "Movies", None),
    ("Pluto TV Documentaries", "Documentary", None), ("NASA TV Media", "Documentary", None),
    ("Now 70's", "Music", "NOW.70s.uk"), ("Now 80's", "Music", "NOW.80s.uk"), ("NOW Rock", "Music", "Now.Rock.uk"),
]
GUIDES = ["PLEX1", "UK1", "AU1", "IE1"]
by = {c["name"]: c for c in json.load(open(sys.argv[1]))["channels"] if c.get("ok")}
rows = []
for name, group, gid in PICK:
    c = by.get(name)
    if not c: print("skipped (not playing):", name); continue
    disp = name.replace("Now 70's", "Now 70s").replace("Now 80's", "Now 80s").replace("Bloomberg Television (US)", "Bloomberg Television")
    attrs = (f' tvg-id="{gid}"' if gid else "") + f' tvg-chno="{len(rows) + 1}" tvg-name="{disp}"' + (f' tvg-logo="{c["logo"]}"' if c.get("logo") else "")
    rows.append(f'#EXTINF:-1{attrs} group-title="{group}",{disp}\n{c["url"]}')
with open(sys.argv[2], "w") as f:
    f.write('#EXTM3U x-tvg-url="' + ",".join(f"https://epgshare01.online/epgshare01/epg_ripper_{g}.xml.gz" for g in GUIDES) + '"\n')
    f.write("# MatriArch TV free channels: streams their owners publish for free viewing, from the curated\n"
            "# Free-TV/IPTV list (github.com/Free-TV/IPTV, which only lists free-to-air and legitimate streams).\n"
            "# Listings come from the public epgshare01 guides. Regenerate with tools/free-channels.py.\n")
    f.write("\n".join(rows) + "\n")
print(len(rows), "channels")
