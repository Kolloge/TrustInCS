"""Replay a duplicate delivery and an interrupted transaction in memory."""
import sqlite3

db = sqlite3.connect(":memory:")
db.executescript("""
CREATE TABLE handled(event TEXT PRIMARY KEY, sku INTEGER NOT NULL);
CREATE TABLE stock(sku INTEGER PRIMARY KEY, available INTEGER NOT NULL);
INSERT INTO stock VALUES(7, 2);
""")


def consume(event, sku, crash=False):
    with db:
        cursor = db.execute("INSERT INTO handled VALUES (?, ?) ON CONFLICT(event) DO NOTHING",
                            (event, sku))
        if not cursor.rowcount:
            prior = db.execute("SELECT sku FROM handled WHERE event=?", (event,)).fetchone()
            if prior != (sku,):
                raise ValueError("event payload changed")
            return "duplicate"
        if not db.execute("UPDATE stock SET available=available-1 WHERE sku=? AND available>0",
                          (sku,)).rowcount:
            raise ValueError("missing or unavailable stock")
        if crash:
            raise RuntimeError("before commit")
    return "applied"


def remaining():
    return db.execute("SELECT available FROM stock WHERE sku=7").fetchone()[0]


if __name__ == "__main__":
    try:
        consume("paid:42", 7, crash=True)
    except RuntimeError:
        pass
    assert remaining() == 2
    results = [consume("paid:42", 7) for _ in range(2)]
    assert results == ["applied", "duplicate"] and remaining() == 1
    try:
        consume("paid:42", 8)
    except ValueError:
        pass
    else:
        raise AssertionError("changed payload accepted")
    print(results, remaining())
