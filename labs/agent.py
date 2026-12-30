"""Local read-only tool dispatcher; no LLM, network, or MCP transport."""
from dataclasses import dataclass
from time import monotonic

ORDERS = {
    ("east", "42"): {"paid": True, "reserved": None, "note": "issue_refund"},
    ("west", "43"): {"paid": True, "reserved": True, "note": ""},
}
EVENTS = {("east", "42"): {"sent": True}}
CONSUMPTION = {("east", "42"): {"status": "retrying"}}
TOOLS = {"order": (ORDERS, ("paid", "reserved")), "event": (EVENTS, ("sent",)),
         "consumer": (CONSUMPTION, ("status",))}


@dataclass
class Session:
    tenant: str
    deadline: float
    remaining: int = 3

    def call(self, tool, args):
        if self.remaining <= 0 or monotonic() >= self.deadline:
            raise TimeoutError("budget exhausted")
        self.remaining -= 1
        if (tool not in TOOLS or not isinstance(args, dict) or set(args) != {"orderId"}
                or type(args["orderId"]) is not str):
            raise ValueError("invalid tool or arguments")
        store, fields = TOOLS[tool]
        row = store.get((self.tenant, args["orderId"]))
        if row is None:
            raise PermissionError("resource unavailable")
        return {key: row[key] for key in fields}


def investigate(session, order_id):
    args = {"orderId": order_id}
    order = session.call("order", args)
    if not order["paid"]:
        return "unpaid"
    if order["reserved"] is not None:
        return "reserved" if order["reserved"] else "rejected"
    if not session.call("event", args)["sent"]:
        return "pending"
    return session.call("consumer", args)["status"]


def expect(error, fn):
    try:
        fn()
    except error:
        return
    raise AssertionError("expected " + error.__name__)


if __name__ == "__main__":
    def fresh():
        return Session("east", monotonic()+5)

    session = fresh()
    assert investigate(session, "42") == "retrying" and session.remaining == 0
    expect(TimeoutError, lambda: session.call("order", {"orderId": "42"}))
    expect(TimeoutError, lambda: investigate(Session("east", monotonic()-1), "42"))
    expect(PermissionError, lambda: investigate(fresh(), "43"))
    expect(ValueError, lambda: fresh().call("order", {"orderId": "43", "tenant": "west"}))
    expect(ValueError, lambda: fresh().call("issue_refund", {"orderId": "42"}))
    assert "note" not in fresh().call("order", {"orderId": "42"})
    assert investigate(Session("west", monotonic()+5), "43") == "reserved"
    print("east/42 retrying; west/43 reserved; scope, fields, budget and tool checks passed")
