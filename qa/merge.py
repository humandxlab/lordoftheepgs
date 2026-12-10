#!/usr/bin/env python3
"""Joins the shards' results into one report. Usage: merge.py <out dir> <shard dir>..."""
import json
import os
import shutil
import sys

out, shards = sys.argv[1], sys.argv[2:]
os.makedirs(out, exist_ok=True)
results, build, missing, selftests = [], "", [], []
for d in shards:
    f = os.path.join(d, "results.json")
    if not os.path.exists(f):
        missing.append(os.path.basename(d))
        continue
    want, rid = os.environ.get("QA_RUN", ""), os.path.join(d, "run-id.txt")
    got = open(rid).read().strip() if os.path.exists(rid) else ""
    if want and got != want:
        missing.append(os.path.basename(d) + f" (stale: from run {got or 'unknown'}, not {want})")
        continue
    data = json.load(open(f))
    build = build or data.get("build", "")
    for r in data["results"]:
        r["build"] = data.get("build", "")
    results += data["results"]
    for name in os.listdir(d):
        if name.endswith((".png", ".txt", ".log")) and name not in ("verdict.txt", "run-log.txt"):
            shutil.copy(os.path.join(d, name), os.path.join(out, name))
    rl = os.path.join(d, "run-log.txt")
    if os.path.exists(rl):
        st = [l.strip() for l in open(rl) if l.startswith("gate self-test:")]
        selftests.append(f"{os.path.basename(d)}: {st[0][15:].strip() if st else 'not run'}")
    if os.path.exists(os.path.join(d, "run-log.txt")):
        shutil.copy(os.path.join(d, "run-log.txt"), os.path.join(out, f"run-log-{os.path.basename(d)}.txt"))
order = ["J00", "J01", "J02", "J08", "J08b", "J03", "J04", "J05", "J06", "J07", "J09", "J10", "J11", "J12", "J13", "J14",
         "J15", "J16", "J17", "J18", "J19", "J20", "J21", "J22", "J23", "J24", "J25",
         "J26", "J27", "J28", "J29", "J30", "J31", "J32", "J33", "J34", "J35", "J36", "J37", "J38", "J39", "J40", "J41"]
results.sort(key=lambda r: order.index(r["id"]) if r["id"] in order else 99)
sys.path.insert(0, os.path.dirname(__file__))
from journeys import Gate  # noqa: E402


class A:
    pass


a = A()
a.out, a.only, a.reqlog = out, [], ""
g = Gate.__new__(Gate)
g.a, g.results = a, results
builds = sorted({r.get("build", "") for r in results})
verdict = g.report(build if len(builds) <= 1 else "MIXED: " + " / ".join(builds))
if len(builds) > 1:
    verdict = "INCOMPLETE"
    with open(os.path.join(out, "verdict.txt"), "w") as f:
        f.write("INCOMPLETE\n")
    with open(os.path.join(out, "report.md"), "a") as f:
        f.write("\nNot a release verdict: the shards tested different APKs.\n")
        for r in results:
            f.write(f"- {r['id']}: {r.get('build', '')}\n")
if missing or len(results) < len(order):
    if verdict != "FAIL":
        verdict = "INCOMPLETE"
        with open(os.path.join(out, "verdict.txt"), "w") as f:
            f.write("INCOMPLETE\n")
    ran = {r["id"] for r in results}
    with open(os.path.join(out, "report.md"), "a") as f:
        f.write(f"\nIncomplete run: shards without results: {missing}; {len(results)} of {len(order)} journeys ran. "
                f"Not run (NOT TESTED): {', '.join(j for j in order if j not in ran)}\n")
with open(os.path.join(out, "report.md"), "a") as f:
    f.write("\nGate self-test per shard: " + "; ".join(selftests) + "\n")
print(verdict)
