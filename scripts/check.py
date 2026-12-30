"""Check the article inventory and inline relative links used by TrustInCS."""
import re
from xml.etree import ElementTree
from pathlib import Path
from urllib.parse import unquote, urlsplit

root = Path(__file__).resolve().parents[1]
home = root / "README.md"
articles = sorted((root / "docs").rglob("*.md"))
errors = []
indexed = set()
links = 0
for page in [home, *articles]:
    body = page.read_text(encoding="utf-8")
    if not body.split("[返回 TrustInCS 目录]")[0].strip(" \n-"):
        errors.append(f"{page}: empty article")
    fence = None
    for number, line in enumerate(body.splitlines(), 1):
        if line.lstrip().startswith("```"):
            fence = number if fence is None else None
            continue
        if fence is not None:
            continue
        for raw in re.findall(r"\]\(([^)]+)\)", line):
            url = urlsplit(raw)
            if url.scheme or url.netloc or not url.path:
                continue
            target = (page.parent / unquote(url.path)).resolve()
            links += 1
            if not target.is_file():
                errors.append(f"{page}:{number}: missing {raw}")
            elif target.suffix == ".svg":
                try:
                    ElementTree.parse(target)
                except ElementTree.ParseError as exc:
                    errors.append(f"{page}:{number}: invalid SVG {exc}")
            if page == home:
                indexed.add(target)
    if fence is not None:
        errors.append(f"{page}:{fence}: unclosed code block")
for page in articles:
    if page not in indexed:
        errors.append(f"{page}: missing from README")
if errors:
    raise SystemExit("\n".join(errors))
print(f"OK: {len(articles)} articles, {links} local links")
