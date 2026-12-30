"""Use a standalone, unmodified Redis 7.2 lab instance on loopback."""
import os
import secrets
from redis import Redis

db = Redis(host="127.0.0.1", port=int(os.getenv("LAB_REDIS_PORT", "6379")),
           decode_responses=True, socket_timeout=4)
prefix = "trust:{" + secrets.token_hex(8) + "}:"
item, floor, cache = [prefix+k for k in ("hash", "floor", "cache")]
# Versions are nonnegative small integers. A missing fence fails closed.
fill = db.register_script("""
local floor = redis.call('GET', KEYS[1])
if not floor or tonumber(ARGV[1]) < tonumber(floor) then return 0 end
redis.call('SET', KEYS[1], ARGV[1])
redis.call('SET', KEYS[2], ARGV[2], 'EX', 60)
return 1
""")
try:
    enc = []
    for size in (64, 65, 1):
        db.hset(item, "name", "x"*size)
        enc.append(db.execute_command("OBJECT", "ENCODING", item))
    assert enc == ["listpack", "hashtable", "hashtable"], enc
    # Old reader already holds v1. The writer commits v2, then invalidates.
    db.delete(cache)
    db.set(cache, "v1", ex=60)
    assert db.get(cache) == "v1"
    db.pipeline(transaction=True).set(floor, 2).delete(cache).execute()
    results = [fill(keys=[floor, cache], args=[v, f"v{v}"]) for v in (1, 2, 3, 2)]
    assert results == [0, 1, 1, 0] and db.get(cache) == "v3"
    db.delete(floor)
    assert fill(keys=[floor, cache], args=[1, "v1"]) == 0
    print(enc, "unguarded=v1 guarded=", results, "final=", db.get(cache))
finally:
    db.delete(item, floor, cache)
    db.close()
