#!/usr/bin/env bash
# Only create and exercise private, disposable Docker instances.
set -euo pipefail
net="trust-mysql-$$-$RANDOM"
src="$net-source"
dst="$net-replica"
password=$(openssl rand -hex 16)
repl=$(openssl rand -hex 16)
owned=()
cleanup() {
  for id in "${owned[@]}"; do docker rm -fv "$id" >/dev/null || true; done
  docker network rm "$net" >/dev/null || true
}
mysql_on() {
  docker exec -e MYSQL_PWD="$password" "$1" mysql --protocol=tcp -h127.0.0.1 -uroot -NBe "$2"
}
ready() {
  for ((i=0;i<100;i++)); do
    if mysql_on "$1" 'SELECT 1' >/dev/null 2>&1; then return; fi
    sleep 1
  done
  echo "MySQL startup timed out: $1" >&2
  return 1
}
docker network create --internal "$net" >/dev/null
trap cleanup EXIT
start_node() {
  local id
  id=$(docker run -d --network "$net" --name "$1" --network-alias "$2" \
    -e MYSQL_ROOT_PASSWORD="$password" mysql:8.4 --server-id="$3" \
    --gtid-mode=ON --enforce-gtid-consistency=ON --log-bin=binlog \
    --innodb-flush-log-at-trx-commit=1 --sync-binlog=1)
  owned+=("$id")
}
start_node "$src" writer 101
start_node "$dst" reader 102
ready "$src"
ready "$dst"
mysql_on "$src" "SELECT VERSION(),@@log_bin,@@binlog_format,@@sync_binlog,@@innodb_flush_log_at_trx_commit;
  SET SESSION sql_log_bin=0;
  CREATE USER 'relay'@'%' IDENTIFIED BY '$repl' REQUIRE SSL;
  GRANT REPLICATION SLAVE ON *.* TO 'relay'@'%';"
# Restrict the stream to events after server bootstrap on these two empty nodes.
pos=$(mysql_on "$src" 'SHOW BINARY LOG STATUS')
read -r file offset rest <<< "$pos"
mysql_on "$dst" "CHANGE REPLICATION SOURCE TO SOURCE_HOST='writer',SOURCE_USER='relay',
  SOURCE_PASSWORD='$repl',SOURCE_SSL=1,SOURCE_LOG_FILE='$file',SOURCE_LOG_POS=$offset;
  START REPLICA;"
sync_replica() {
  local result
  result=$(mysql_on "$dst" "SELECT WAIT_FOR_EXECUTED_GTID_SET('$1',30)")
  if [[ "$result" != 0 ]]; then
    mysql_on "$dst" "SELECT LAST_ERROR_NUMBER,LAST_ERROR_MESSAGE FROM performance_schema.replication_connection_status;
      SELECT LAST_ERROR_NUMBER,LAST_ERROR_MESSAGE FROM performance_schema.replication_applier_status_by_worker;"
    return 1
  fi
}
gtids() { mysql_on "$src" "SELECT GTID_SUBTRACT(@@GLOBAL.gtid_executed,'$base')"; }
base=$(mysql_on "$src" 'SELECT @@GLOBAL.gtid_executed')
mysql_on "$src" 'CREATE DATABASE orders_lab;
  CREATE TABLE orders_lab.stock(id INT PRIMARY KEY,n INT) ENGINE=InnoDB;
  INSERT INTO orders_lab.stock VALUES(41,2)'
sync_replica "$(gtids)"
mysql_on "$dst" "STOP REPLICA SQL_THREAD"
mysql_on "$src" 'UPDATE orders_lab.stock SET n=n-1 WHERE id=41 AND n>0'
target=$(gtids)
[[ -n "$target" ]]
[[ $(mysql_on "$dst" "SELECT WAIT_FOR_EXECUTED_GTID_SET('$target',1)") == 1 ]]
[[ $(mysql_on "$dst" "SELECT n FROM orders_lab.stock") == 2 ]]
mysql_on "$dst" 'START REPLICA SQL_THREAD'
sync_replica "$target"
[[ $(mysql_on "$dst" "SELECT n FROM orders_lab.stock") == 1 ]]
echo "GTID barrier: stale=2 timeout=1 caught_up=1"
mysql_on "$src" "SHOW BINLOG EVENTS IN '$file' FROM $offset LIMIT 80" | cut -f3 | sort | uniq -c
# One committed row plus an open transaction. Observe the lock before killing our own container.
docker exec -e MYSQL_PWD="$password" "$src" mysql -uroot -e \
  'BEGIN; UPDATE orders_lab.stock SET n=99 WHERE id=41; SELECT SLEEP(120)' >/dev/null 2>&1 &
client=$!
for ((i=0;i<30;i++)); do
  active=$(mysql_on "$src" "SELECT COUNT(*) FROM information_schema.innodb_trx WHERE trx_rows_modified>0 AND trx_query LIKE 'SELECT SLEEP%'")
  if [[ $active == 1 ]]; then break; fi
  sleep 1
done
[[ $active == 1 ]]
docker kill --signal=KILL "${owned[0]}" >/dev/null
wait "$client" || true
docker start "${owned[0]}" >/dev/null
ready "$src"
[[ $(mysql_on "$src" 'SELECT n FROM orders_lab.stock WHERE id=41 FOR UPDATE') == 1 ]]
[[ $(mysql_on "$src" "SELECT GTID_SUBSET('$target',@@GLOBAL.gtid_executed)") == 1 ]]
echo "restart: committed=1 uncommitted=99 discarded, GTIDs retained"
