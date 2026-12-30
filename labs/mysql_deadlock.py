"""Create a two-row lock cycle on an isolated MySQL 8.4 table."""
from concurrent.futures import ThreadPoolExecutor
from contextlib import closing
from threading import Barrier
import secrets
import os
import pymysql

table = "transfer_" + secrets.token_hex(6)
barrier = Barrier(2)


def connection():
    return pymysql.connect(host="127.0.0.1", user=os.environ["LAB_MYSQL_USER"],
                           password=os.environ["LAB_MYSQL_PASSWORD"], database="trust_lab",
                           port=int(os.getenv("LAB_MYSQL_PORT", "3306")), autocommit=True,
                           read_timeout=15)


def transfer(src, dst):
    with closing(connection()) as db, db.cursor() as c:
        c.execute("SET SESSION innodb_lock_wait_timeout=8")
        db.begin()
        try:
            c.execute(f"UPDATE {table} SET n=n-10 WHERE id=%s", (src,))
            barrier.wait(timeout=5)
            c.execute(f"UPDATE {table} SET n=n+10 WHERE id=%s", (dst,))
            db.commit()
            return "committed"
        except pymysql.err.OperationalError as error:
            db.rollback()
            if error.args[0] != 1213:
                raise
            return "deadlock"


with closing(connection()) as admin, admin.cursor() as c:
    c.execute("SELECT @@innodb_deadlock_detect")
    assert c.fetchone()[0] == 1, "Use a lab server with deadlock detection enabled"
    c.execute(f"CREATE TABLE {table}(id INT PRIMARY KEY,n INT NOT NULL) ENGINE=InnoDB")
    try:
        c.execute(f"INSERT INTO {table} VALUES (1,100),(2,100)")
        with ThreadPoolExecutor(2) as pool:
            jobs = [pool.submit(transfer, 1, 2), pool.submit(transfer, 2, 1)]
            outcomes = sorted(job.result() for job in jobs)
        assert outcomes == ["committed", "deadlock"]
        c.execute(f"SELECT n FROM {table} ORDER BY n")
        assert c.fetchall() == ((90,), (110,))
        print(outcomes, "balances=90,110")
    finally:
        c.execute(f"DROP TABLE {table}")
