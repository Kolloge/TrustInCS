"""Deterministic lexical retrieval over the checked-out knowledge base. No network."""
import json
import math
import re
import sys
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1] / "docs"


def tokenize(text):
    for word in re.findall(r"[a-z0-9_]+|[\u4e00-\u9fff]+", text.lower()):
        if word.isascii() or len(word) == 1:
            yield word
        else:
            yield from (word[i:i+2] for i in range(len(word)-1))


def chunks(allowed):
    for path in sorted(ROOT.rglob("*.md")):
        name = path.relative_to(ROOT).as_posix()
        if name not in allowed:
            continue
        title = section = ""
        lines = []
        fence = False
        for line in path.read_text(encoding="utf-8").splitlines() + ["## END"]:
            if line.strip().startswith(chr(96)*3):
                fence = not fence
                continue
            if fence or line.startswith(("![", "[返回", "---")):
                continue
            if line.startswith("# "):
                title = line[2:]
            elif line.startswith(("## ", "### ")):
                if lines:
                    yield name, section, Counter(tokenize(" ".join([title, section, *lines])))
                section, lines = line.lstrip("# "), []
            elif line.strip():
                lines.append(re.sub(r"\]\([^)]+\)", "]", line))


def search(query, allowed, k=3, method="bm25"):
    corpus = list(chunks(allowed))
    if not corpus:
        return []
    n = len(corpus)
    avg = sum(sum(tf.values()) for _, _, tf in corpus) / n
    df = Counter(t for _, _, tf in corpus for t in tf)
    terms = sorted(set(tokenize(query)))
    best = {}
    for name, section, tf in corpus:
        scale = 1.2 * (0.25 + 0.75 * sum(tf.values()) / avg)
        score = 0
        for t in terms:
            if tf[t]:
                idf = math.log(1 + (n - df[t] + 0.5) / (df[t] + 0.5))
                score += 1 if method == "overlap" else idf * tf[t] * 2.2 / (tf[t] + scale)
        if score > best.get(name, (0, ""))[0]:
            best[name] = score, section
    return sorted(((v[0], key, v[1]) for key, v in best.items()), key=lambda x: (-x[0], x[1]))[:k]


if __name__ == "__main__":
    allowed = {p.relative_to(ROOT).as_posix() for p in ROOT.rglob("*.md")}
    if len(sys.argv) > 1:
        for score, name, section in search(" ".join(sys.argv[1:]), allowed):
            print(f"{score:.2f}", name, section)
    else:
        cases = json.loads(Path(__file__).with_name("queries.json").read_text(encoding="utf-8"))
        for method in ("overlap", "bm25"):
            ranks = []
            for query, gold in cases:
                assert gold in allowed
                results = [name for _, name, _ in search(query, allowed, method=method)]
                ranks.append(results.index(gold)+1 if gold in results else 0)
            print(method, ranks, "Hit@3", sum(bool(r) for r in ranks)/len(ranks),
                  "MRR@3", round(sum(1/r for r in ranks if r)/len(ranks), 3))
            if method == "bm25":
                assert all(ranks), "check missing evidence"
        q, excluded = cases[0]
        assert not search(q, set())
        assert all(name != excluded for _, name, _ in search(q, allowed-{excluded}, k=100))
        assert not search("unseenidentifier991827", allowed)
