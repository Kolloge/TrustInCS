"""Independent transactions on a disposable table in trust_lab."""
import os
import secrets
from contextlib import closing
import pymysql


def connect():
    return pymysql.connect(host="127.0.0.1", database="trust_lab", autocommit=True,
                           port=int(os.getenv("LAB_MYSQL_PORT", "3306")),
                           user=os.environ["LAB_MYSQL_USER"],
                           password=os.environ["LAB_MYSQL_PASSWORD"], read_timeout=10)


def blocked(cursor, sql):
    try:
        cursor.execute(sql)
    except pymysql.err.OperationalError as exc:
        if exc.args[0] != 1205:
            raise
        return True
    return False


def read(cursor, sql):
    cursor.execute(sql)
    return cursor.fetchone()[0]


t = "inventory_" + secrets.token_hex(6)
q = f"SELECT n FROM {t} WHERE id=10"
with closing(connect()) as a, closing(connect()) as b, a.cursor() as x, b.cursor() as y:
    x.execute(f"CREATE TABLE {t}(id INT PRIMARY KEY, n INT NOT NULL) ENGINE=InnoDB")
    try:
        x.execute(f"INSERT INTO {t} VALUES (10,2),(20,2),(30,2)")
        y.execute("SET SESSION innodb_lock_wait_timeout=1")
        for level in ("READ UNCOMMITTED", "READ COMMITTED", "REPEATABLE READ"):
            x.execute("SET SESSION TRANSACTION ISOLATION LEVEL " + level)
            b.begin()
            y.execute(f"UPDATE {t} SET n=9 WHERE id=10")
            a.begin()
            dirty = read(x, q)
            assert dirty == (9 if level == "READ UNCOMMITTED" else 2), dirty
            b.rollback()
            assert read(x, q) == 2
            a.rollback()
            print(level, "during uncommitted write", dirty)

        x.execute("SET SESSION TRANSACTION ISOLATION LEVEL SERIALIZABLE")
        a.begin()
        assert read(x, q) == 2
        assert blocked(y, f"UPDATE {t} SET n=3 WHERE id=10")
        a.rollback()
        print("SERIALIZABLE plain SELECT blocked writer")

        for level in ("READ COMMITTED", "REPEATABLE READ"):
            x.execute("SET SESSION TRANSACTION ISOLATION LEVEL " + level)
            a.begin()
            x.execute(f"SELECT id FROM {t} WHERE id=15 FOR UPDATE")
            assert not x.fetchall()
            b.begin()
            waiting = blocked(y, f"INSERT INTO {t} VALUES(15,2)")
            assert waiting == (level == "REPEATABLE READ")
            b.rollback()
            a.rollback()
            print(level, "missing key insert blocked", waiting)
            a.begin()
            assert read(x, q + " FOR UPDATE") == 2
            b.begin()
            assert y.execute(f"INSERT INTO {t} VALUES(15,2)") == 1
            b.rollback()
            a.rollback()

        a.begin()
        y.execute(f"UPDATE {t} SET n=3 WHERE id=10")
        assert read(x, q) == 3  # first consistent read after BEGIN
        for value in (4, 5, 6):
            y.execute(f"UPDATE {t} SET n=%s WHERE id=10", (value,))
            assert read(x, q) == 3
        assert read(x, q + " FOR UPDATE") == 6
        x.execute("SAVEPOINT before_sale")
        x.execute(f"UPDATE {t} SET n=n-1 WHERE id=10")
        assert read(x, q) == 5
        x.execute("ROLLBACK TO SAVEPOINT before_sale")
        assert read(x, q + " FOR UPDATE") == 6
        a.rollback()
        assert read(y, q) == 6
        print("RR versions=3,3,3 current=6 own=5 restored=6")
    finally:
        a.rollback()
        b.rollback()
        x.execute(f"DROP TABLE {t}")
