"""Run an order through a rule chain and a carrier-specific unit conversion."""
from dataclasses import dataclass, replace


@dataclass(frozen=True)
class Order:
    address: str
    grams: int
    carrier: str


def quote(order, inventory, send):
    rules = [
        ("address", lambda: bool(order.address.strip())),
        ("weight", lambda: order.grams > 0),
        ("carrier", lambda: order.carrier in adapters),
        ("stock", inventory),
    ]
    adapters = {"kg": lambda g: 1 + (g - 1) // 1000, "grams": lambda g: g}
    for reason, valid in rules:
        if not valid():
            return reason
    return send(order.carrier, adapters[order.carrier](order.grams))


if __name__ == "__main__":
    calls = []
    def stock():
        calls.append("stock")
        return True

    def send(carrier, amount):
        calls.append((carrier, amount))
        return amount

    base = Order("road", 1001, "kg")
    for invalid, field in [(replace(base, address=" "), "address"),
                           (replace(base, grams=0), "weight"),
                           (replace(base, carrier="missing"), "carrier")]:
        assert quote(invalid, stock, send) == field
    assert not calls
    assert quote(base, lambda: False, send) == "stock" and not calls
    for g, billed in [(1,1), (999,1), (1000,1), (1001,2)]:
        assert quote(replace(base, grams=g), stock, send) == billed
    assert quote(replace(base, carrier="grams"), stock, send) == 1001
    assert len(calls) == 10
    print(calls)
