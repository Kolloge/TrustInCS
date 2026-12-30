"""Two durable SQLite files, an in-memory transport and deterministic fault injection."""
import sqlite3
from pathlib import Path
from tempfile import TemporaryDirectory
from contextlib import closing


class Interrupted(Exception):
    pass


def stop(fault, location):
    if fault == location:
        raise Interrupted(location)


def pay(db, fault):
    with db:
        changed = db.execute("UPDATE orders SET paid=1 WHERE id=42 AND paid=0").rowcount
        if changed:
            stop(fault, "before_event")
            db.execute("INSERT INTO outbox VALUES ('paid:42', 7, 0)")


def relay(db, queue, fault):
    for event, sku in db.execute("SELECT event,sku FROM outbox WHERE sent=0").fetchall():
        queue.append((event, sku))
        stop(fault, "after_send")
        with db:
            db.execute("UPDATE outbox SET sent=1 WHERE event=?", (event,))


def deliver(db, queue, fault):
    event, sku = queue[0]
    with db:
        first = db.execute("INSERT INTO handled VALUES (?,?) ON CONFLICT(event) DO NOTHING",
                           (event, sku)).rowcount
        if first:
            if db.execute("UPDATE stock SET n=n-1 WHERE sku=? AND n>0", (sku,)).rowcount != 1:
                raise ValueError("inventory unavailable")
        elif db.execute("SELECT sku FROM handled WHERE event=?", (event,)).fetchone() != (sku,):
            raise ValueError("conflicting payload")
        stop(fault, "before_commit")
    stop(fault, "before_ack")
    queue.pop(0)


def trial(folder, fault):
    orders, stock = folder / "orders.db", folder / "stock.db"
    queue, attempts = [], 0
    with closing(sqlite3.connect(orders)) as a, closing(sqlite3.connect(stock)) as b:
        a.executescript("""
          CREATE TABLE orders(id INTEGER PRIMARY KEY, paid INTEGER);
          INSERT INTO orders VALUES(42,0);
          CREATE TABLE outbox(event TEXT PRIMARY KEY, sku INTEGER, sent INTEGER);
        """)
        b.executescript("""
          CREATE TABLE stock(sku INTEGER PRIMARY KEY, n INTEGER CHECK(n>=0));
          INSERT INTO stock VALUES(7,2);
          CREATE TABLE handled(event TEXT PRIMARY KEY, sku INTEGER);
        """)
        try:
            pay(a, fault)
            relay(a, queue, fault)
            attempts += 1
            deliver(b, queue, fault)
        except Interrupted as exc:
            assert str(exc) == fault
        else:
            assert fault is None
        snapshot = (a.execute("SELECT paid FROM orders").fetchone()[0],
                    a.execute("SELECT sent FROM outbox").fetchone(),
                    len(queue), b.execute("SELECT n FROM stock").fetchone()[0])
        assert snapshot == {
            None: (1, (1,), 0, 1), "before_event": (0, None, 0, 2),
            "after_send": (1, (0,), 1, 2), "before_commit": (1, (1,), 1, 2),
            "before_ack": (1, (1,), 1, 1)
        }[fault]
    with closing(sqlite3.connect(orders)) as a, closing(sqlite3.connect(stock)) as b:
        pay(a, None)
        relay(a, queue, None)
        while queue:
            attempts += 1
            deliver(b, queue, None)
        assert a.execute("SELECT sent FROM outbox").fetchall() == [(1,)]
        assert b.execute("SELECT * FROM handled").fetchall() == [("paid:42", 7)]
        assert b.execute("SELECT n FROM stock").fetchone() == (1,)
        assert attempts == (1 if fault in (None, "before_event") else 2)
        print(f"{str(fault):14} snapshot={snapshot} attempts={attempts} stock=1")


if __name__ == "__main__":
    for point in (None, "before_event", "after_send", "before_commit", "before_ack"):
        with TemporaryDirectory() as folder:
            trial(Path(folder), point)
