"""Deterministic routing model. Times are virtual milliseconds, no HTTP traffic."""
from dataclasses import dataclass


@dataclass
class Result:
    elapsed: int
    calls: list
    outcome: str


def route(path, candidates, service_ms, outer, inner, deadline, attempt_limit=80):
    if not path.startswith("/orders/") or not path[len("/orders/"):]:
        return Result(0, [], "no route")
    if not candidates:
        return Result(0, [], "no endpoint")
    now, calls = 0, []
    for _ in range(outer):
        for _ in range(inner):
            remaining = deadline - now
            if remaining <= 0:
                return Result(now, calls, "deadline")
            endpoint = candidates[len(calls) % len(candidates)]
            wait = min(remaining, attempt_limit)
            calls.append((endpoint, now, wait))
            now += min(wait, service_ms[endpoint])
            if service_ms[endpoint] <= wait:
                return Result(now, calls, "success")
    return Result(now, calls, "exhausted")


if __name__ == "__main__":
    def run(endpoints, budget, outer=2, inner=2, path="/orders/42"):
        result = route(path, endpoints, {"A": 200, "B": 35}, outer, inner, budget)
        print(endpoints, budget, result)
        return result
    assert run(["A"], 400).elapsed == 320
    assert run(["A"], 150).calls == [("A", 0, 80), ("A", 80, 70)]
    assert run(["A", "B"], 150).elapsed == 115
    assert run(["B"], 150).elapsed == 35
    assert run([], 150).outcome == "no endpoint"
    assert run(["A"], 150, path="/ordersX/42").outcome == "no route"
    assert run(["A"], 400, outer=1, inner=1).elapsed == 80
