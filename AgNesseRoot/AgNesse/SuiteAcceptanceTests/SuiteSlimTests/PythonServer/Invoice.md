{
  "type": "test",
  "tags": [],
  "help": null,
  "prune": false
}
# An invoice written in Python

`Invoice` prices a line, totals a bill, and reads a JSON object. `Tax` is a library. `Register` delegates to the invoice. `PriceList.query` returns the rows of a query table.

```agnesse
define COMMAND_PATTERN
python3 slim/python/slim.py
```

```agnesse
define SLIM_PORT
1
```

| invoice.Invoice |
| --- |
| sku | qty | price | line? |
| pen | 2 | 1.50 | 3.00 |
| notebook | 1 | 4.00 | 4.00 |

| library |
| --- |
| invoice.Tax | 0.20 |

| script | invoice.Invoice |
| --- | --- |
| add line; | pen | 2 | 1.50 |
| add line; | notebook | 1 | 4.00 |
| check | total | 7.00 |
| $saved= | total |
| check | echo | $saved | $saved |
| check | kind | {"kind":"id"} | id |
| check | tax on | 7.00 | 1.40 |
| check | refuse | EXCEPTION:=~/closed/ |
| check | missing | EXCEPTION:=~/NO_METHOD_IN_CLASS/ |

| query:invoice.PriceList |
| --- |
| sku | price |
| pen | 1.50 |
| notebook | 4.00 |

| script | invoice.Register |
| --- | --- |
| add line; | pen | 1 | 1.50 |
| check | total | 1.50 |
