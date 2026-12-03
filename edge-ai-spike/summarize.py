"""Summarises the spike's results.csv per engine and prompt variant (plan #366 T2).

Usage: python3 edge-ai-spike/summarize.py docs/plans/spike-edge-ai-results.csv
"""
import csv
import sys
from collections import Counter, defaultdict


def percentile(values, share):
    """Nearest-rank percentile; with 20 samples p95 is the second-largest."""
    ordered = sorted(values)
    return ordered[max(0, -(-len(ordered) * share // 100) - 1)]


rows = defaultdict(list)
with open(sys.argv[1], newline="") as source:
    for row in csv.DictReader(source):
        rows[(row["engine"], row["variant"])].append(row)

for (engine, variant), series in rows.items():
    outcomes = Counter(row["outcome"] for row in series)
    answered = [row for row in series if row["total_ms"]]
    print(f"{engine} / {variant}: {len(series)} requests, outcomes {dict(outcomes)}")
    if not answered:
        continue
    total = [int(row["total_ms"]) for row in answered]
    first = [int(row["first_chunk_ms"]) for row in answered]
    tokens = [int(row["engine_tokens"]) for row in answered if row["engine_tokens"]]
    chars = [int(row["system_chars"]) for row in answered]
    print(f"  valid {outcomes['valid']} of {len(answered)} answered ({100 * outcomes['valid'] / len(answered):.0f} %)")
    for column, label in (("sdk_outcome", "accepted by the SDK check alone"), ("flattened_outcome", "valid after flattening inline children")):
        count = sum(1 for row in answered if row[column] == "valid")
        print(f"  {label}: {count} of {len(answered)} ({100 * count / len(answered):.0f} %)")
    print(f"  total ms: p50 {percentile(total, 50)}, p95 {percentile(total, 95)}, min {min(total)}, max {max(total)}")
    print(f"  first chunk ms: p50 {percentile(first, 50)}, p95 {percentile(first, 95)}")
    print(f"  system prompt chars: {min(chars)}-{max(chars)}" + (f"; engine tokens: {min(tokens)}-{max(tokens)}" if tokens else ""))
    print(f"  output chars: {min(int(r['output_chars']) for r in answered)}-{max(int(r['output_chars']) for r in answered)}")
    pruned = sum(1 for row in answered if row["pruned_refuses"] == "true")
    if pruned:
        print(f"  valid answers the pruned catalog alone would refuse: {pruned}")
