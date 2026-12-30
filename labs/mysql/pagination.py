"""Deterministic keyset pagination across ties and a newer insert."""
from contextlib import closing
import os
import secrets
import pymysql

table = "feed_" + secrets.token_hex(6)
with closing(pymysql.connect(host="127.0.0.1", port=int(os.getenv("LAB_MYSQL_PORT", "3306")),
                             user=os.environ["LAB_MYSQL_USER"], password=os.environ["LAB_MYSQL_PASSWORD"],
                             database="trust_lab", autocommit=True)) as db, db.cursor() as c:
    c.execute(f"""CREATE TABLE {table}(id INT PRIMARY KEY, ts INT NOT NULL,
                  KEY feed(ts DESC,id DESC)) ENGINE=InnoDB""")
    try:
        c.executemany(f"INSERT INTO {table} VALUES(%s,%s)", [(i, i // 4) for i in range(1, 12)])

        def ids(where="TRUE", args=(), offset=0):
            c.execute(f"SELECT id FROM {table} WHERE {where} ORDER BY ts DESC,id DESC "
                      "LIMIT 3 OFFSET %s", (*args, offset))
            return tuple(r[0] for r in c.fetchall())

        first = ids()
        assert first == (11, 10, 9)
        assert ids("ts < %s", (2,)) == (7, 6, 5)
        c.execute(f"INSERT INTO {table} VALUES (12,3)")
        shifted = ids(offset=3)
        after = ids("ts < %s OR (ts = %s AND id < %s)", (2, 2, first[-1]))
        assert shifted == (9, 8, 7)
        assert after == (8, 7, 6)
        print("first", first, "offset", shifted, "keyset", after)
    finally:
        c.execute(f"DROP TABLE {table}")
