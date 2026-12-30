"""Compare two access paths; optimizer timings and index choices are observations."""
import secrets
import os
from contextlib import closing
import pymysql

table = "orders_" + secrets.token_hex(6)
with closing(pymysql.connect(host="127.0.0.1", port=int(os.getenv("LAB_MYSQL_PORT", "3306")),
                             user=os.environ["LAB_MYSQL_USER"], password=os.environ["LAB_MYSQL_PASSWORD"],
                             database="trust_lab", autocommit=True)) as db, db.cursor() as c:
    c.execute(f"""CREATE TABLE {table}(id BIGINT PRIMARY KEY, buyer INT NOT NULL,
                state VARCHAR(10) NOT NULL, created_at INT NOT NULL, KEY buyer_only(buyer),
                KEY feed(buyer,state,created_at DESC,id DESC)) ENGINE=InnoDB""")
    try:
        c.executemany(f"INSERT INTO {table} VALUES (%s,%s,%s,%s)",
                      [(i, i%10, "PENDING" if i%3 == 0 else "PAID", i//100)
                       for i in range(1, 10001)])
        pages = []
        for index in ("buyer_only", "feed"):
            query = f"""SELECT id, created_at FROM {table} FORCE INDEX ({index})
                        WHERE buyer=2 AND state='PAID'
                        ORDER BY created_at DESC,id DESC LIMIT 20"""
            c.execute("EXPLAIN ANALYZE " + query)
            print(index, c.fetchone()[0])
            c.execute(query)
            pages.append(c.fetchall())
        assert len(pages[0]) == 20 and pages[0] == pages[1]
        print("same ordered page:", pages[0][0], pages[0][-1])
    finally:
        c.execute(f"DROP TABLE {table}")
