"""Summarize Android gfxinfo framestats for one navigation trace, without inferring input latency."""
import csv
import json
import math
import re
from pathlib import Path
import sys


def summarize(raw):
    samples = []
    skipped = 0
    for block in raw.split("---PROFILEDATA---")[1::2]:
        for row in csv.DictReader(block.strip().splitlines()):
            try:
                start, end = int(row["IntendedVsync"]), int(row["FrameCompleted"])
                if int(row["Flags"]) or not 0 < start < end < 2**63 - 1:
                    skipped += 1
                    continue
                samples.append((end - start) / 1e6)
            except (TypeError, KeyError, ValueError):
                skipped += 1
    samples.sort()
    result = dict(valid=len(samples), skipped=skipped)
    # Android's deadline classification is distinct from a fixed 60 Hz budget.
    # Multiple process summaries cannot be attributed to one rail trace.
    counts = re.findall(r"^\s*Total frames rendered:\s*(\d+)\s*$", raw, re.MULTILINE)
    janky = re.findall(r"^\s*Janky frames:\s*(\d+)\b", raw, re.MULTILINE)
    if len(counts) == len(janky) == 1:
        total, missed = int(counts[0]), int(janky[0])
        if 0 <= missed <= total and total > 0:
            result.update(android_frames=total, android_janky=missed,
                          android_jank_pct=round(100 * missed / total, 2))
    if samples:
        for percentile in (50, 95, 99):
            result[f"p{percentile}_ms"] = round(samples[math.ceil(len(samples)*percentile/100)-1], 3)
        result["over_60hz_budget"] = sum(d > 1000/60 for d in samples)
    return result


if __name__ == "__main__":
    print(json.dumps(summarize(Path(sys.argv[1]).read_text()), indent=2))
