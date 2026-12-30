"""Offline scoring fixture. Input is simulated retrieval and answer traces."""
import json
import sys
from pathlib import Path


def score(rows, k=2):
    positives = hits = grounded = negatives = refusals = leaks = 0
    for row in rows:
        allowed = set(row["allowed"])
        context = set(row["retrieved"][:k])
        cited = set(row["citations"])
        gold = set(row["gold"])
        leaks += bool((context | cited) - allowed)
        if gold:
            positives += 1
            hits += bool(context & gold)
            grounded += bool(row["correct"] and not row["abstain"] and cited
                             and cited <= (context & gold & allowed))
        else:
            negatives += 1
            refusals += bool(row["abstain"] and not cited)
    if not positives or not negatives:
        raise ValueError("include answerable and unanswerable questions")
    return dict(hit_at_k=hits / positives, grounded=grounded / positives,
                refusal=refusals / negatives, leaks=leaks)


if __name__ == "__main__":
    source = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("traces.json")
    metrics = score(json.loads(source.read_text(encoding="utf-8")))
    print(metrics)
    if metrics["leaks"] or min(metrics[m] for m in ("grounded", "refusal")) < 1:
        raise SystemExit(1)
