"""Two sessions, one disposable InnoDB table. Requires CREATE/DROP in a lab schema."""
import os
import secrets
from contextlib import closing
import pymysql


def connect():
    return pymysql.connect(host="127.0.0.1", port=int(os.getenv("LAB_MYSQL_PORT", "3306")),
                           user=os.environ["LAB_MYSQL_USER"], password=os.environ["LAB_MYSQL_PASSWORD"],
                           database="trust_lab", autocommit=True, read_timeout=10)


table = "stock_" + secrets.token_hex(6)
with closing(connect()) as a, closing(connect()) as b, a.cursor() as x, b.cursor() as y:
    x.execute(f"CREATE TABLE {table}(id INT PRIMARY KEY, n INT NOT NULL) ENGINE=InnoDB")
    try:
        x.execute(f"INSERT INTO {table} VALUES(1,2)")
        y.execute("SET SESSION innodb_lock_wait_timeout=1")
        for isolation, expected in (("REPEATABLE READ", [2, 2, 1]), ("READ COMMITTED", [2, 1, 1])):
            query = f"SELECT n FROM {table} WHERE id=1"
            y.execute(f"UPDATE {table} SET n=2 WHERE id=1")
            x.execute("SET SESSION TRANSACTION ISOLATION LEVEL " + isolation)
            a.begin()
            x.execute(query)
            seen = [x.fetchone()[0]]
            y.execute(f"UPDATE {table} SET n=1 WHERE id=1")
            for statement in (query, query + " FOR UPDATE"):
                x.execute(statement)
                seen.append(x.fetchone()[0])
            assert seen == expected, seen
            try:
                y.execute(f"UPDATE {table} SET n=0 WHERE id=1")
            except pymysql.err.OperationalError as err:
                if err.args[0] != 1205:
                    raise
            else:
                raise AssertionError("missing row lock")
            a.rollback()
            assert y.execute(f"UPDATE {table} SET n=n-1 WHERE id=1 AND n>0") == 1
            assert y.execute(f"UPDATE {table} SET n=n-1 WHERE id=1 AND n>0") == 0
            print(isolation, seen, "blocked=1205 conditional writes=1,0")
    finally:
        a.rollback()
        x.execute(f"DROP TABLE {table}")
