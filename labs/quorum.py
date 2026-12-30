"""Enumerate fixed replicas with a single completed write and no repair."""
from itertools import combinations, product


def examples(n, w, r):
    members = range(n)
    pairs = product(combinations(members, w), combinations(members, r))
    return [(written, read) for written, read in pairs if set(written).isdisjoint(read)]


for n in range(1, 8):
    for w, r in product(range(1, n+1), repeat=2):
        stale = examples(n, w, r)
        assert bool(stale) == (w+r <= n)
        if n == 3 and w == 2:
            print(f"N=3 W=2 R={r} disjoint={len(stale)} example={stale[:1]}")
# The write is on nodes 0 and 1. Node 2 replies before node 1.
versions = [8, 8, 7]
answers = [versions[i] for i in (2, 1)]
assert answers[0] == 7 and max(answers) == 8
print("first response:", answers[0], "maximum version:", max(answers))
