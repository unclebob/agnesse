"""A shop invoice, its tax, and the price list a query table reads."""
from decimal import Decimal


def money(amount):
    return f"{Decimal(amount).quantize(Decimal('0.01'))}"


class Invoice:
    def __init__(self):
        self._sku = ""
        self._qty = 0
        self._price = Decimal("0.00")
        self._lines = []

    def set_sku(self, sku: str) -> None:
        self._sku = sku

    def set_qty(self, qty: int) -> None:
        self._qty = qty

    def set_price(self, price: str) -> None:
        self._price = Decimal(price)

    def line(self) -> str:
        return money(Decimal(self._qty) * self._price)

    def execute(self) -> None:
        self._lines.append({
            "sku": self._sku,
            "qty": str(self._qty),
            "price": money(self._price),
            "line": self.line(),
        })

    def total(self) -> str:
        amount = sum((Decimal(row["line"]) for row in self._lines), Decimal("0.00"))
        return money(amount)

    def query(self):
        return [{"sku": row["sku"], "qty": row["qty"], "price": row["price"]} for row in self._lines]

    def add_line(self, sku, qty, price) -> None:
        self.set_sku(str(sku))
        self.set_qty(int(qty))
        self.set_price(str(price))
        self.execute()

    def echo(self, text):
        return text

    def kind(self, record: dict) -> str:
        return str(record.get("kind", ""))

    def refuse(self):
        raise RuntimeError("closed")


class Tax:
    def __init__(self, rate="0.20"):
        self.rate = Decimal(rate)

    def tax_on(self, amount: str) -> str:
        return money(Decimal(amount) * self.rate)


class Register:
    def __init__(self):
        self.system_under_test = Invoice()

    def get_sut(self):
        return self.system_under_test


class PriceList:
    def query(self):
        return [
            {"sku": "pen", "price": "1.50"},
            {"sku": "notebook", "price": "4.00"},
        ]
