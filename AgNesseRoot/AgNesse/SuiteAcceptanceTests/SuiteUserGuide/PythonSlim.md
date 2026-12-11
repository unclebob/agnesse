{
  "type": "test",
  "tags": [],
  "help": null,
  "prune": false
}
# Slim in Python

`python3 slim/python/slim.py` is a Slim 0.5 server for fixtures written in Python. It uses the standard library only. `COMMAND_PATTERN` is the process `AgNesse` starts. The first token must not contain `java`, or `AgNesse` treats it as a Java command. `AgNesse` appends the Slim port. Port `1` is stdin and stdout. Any other port is one connection on `127.0.0.1`.

`import` adds a directory to the module search path, or a module prefix when the cell is not a directory. A table names a class as `module.Class`. A wiki name such as `add line` or `set qty` is called as `add_line` or `set_qty`. A parameter annotated `dict` is read from a JSON object. `query` returns a list of rows, and a dict row is sent as name/value pairs.

`get_sut`, or an attribute named `system_under_test` or `SystemUnderTest`, is the system under test. An instance whose name starts with `library` is searched after the fixture and that object. An exception whose class name contains `StopTest`, `StopSuite`, `IgnoreScriptTest`, or `IgnoreAllTests` is reported as `ABORT_SLIM_TEST`, `ABORT_SLIM_SUITE`, `IGNORE_SCRIPT_TEST`, or `IGNORE_ALL_TESTS`.

`AgNesseRoot/files/agnesse/tiny_slim.py` is the small protocol demo still used by the property and sequence pages. It answers `world` from `hello`. It does not load a fixture class.

The shop classes are `slim/python/fixtures/invoice.py`. `Gate` is `slim/python/fixtures/gate.py`. A decision table prices a line. A script totals the bill, stores `$saved`, and asks the tax library. A query reads the price list. A register delegates to the invoice. A sequence opens the gate, and a second sequence books the one safe seat on two threads. The same tables are acceptance tests under `SuiteSlimTests.PythonServer`.

```
python3 slim/python/slim.py
```

```
| Import |
| slim/python/fixtures |

| invoice.Invoice |
| sku | qty | price | line? |
| pen | 2 | 1.50 | 3.00 |
```

| script | page driver |
| --- | --- |
| given page | GuideInvoice | with content | &#96;&#96;&#96;agnesse<br>define COMMAND_PATTERN<br>python3 slim/python/slim.py<br>&#96;&#96;&#96;<br><br>&#96;&#96;&#96;agnesse<br>define SLIM_PORT<br>1<br>&#96;&#96;&#96;<br><br>\| Import \|<br>\| --- \|<br>\| slim/python/fixtures \|<br><br>\| invoice.Invoice \|<br>\| --- \|<br>\| sku \| qty \| price \| line? \|<br>\| pen \| 2 \| 1.50 \| 3.00 \|<br>\| notebook \| 1 \| 4.00 \| 4.00 \|<br><br>\| library \|<br>\| --- \|<br>\| invoice.Tax \| 0.20 \|<br><br>\| script \| invoice.Invoice \|<br>\| --- \| --- \|<br>\| add line; \| pen \| 2 \| 1.50 \|<br>\| add line; \| notebook \| 1 \| 4.00 \|<br>\| check \| total \| 7.00 \|<br>\| $saved= \| total \|<br>\| check \| echo \| $saved \| $saved \|<br>\| check \| kind \| {&quot;kind&quot;:&quot;id&quot;} \| id \|<br>\| check \| tax on \| 7.00 \| 1.40 \|<br>\| check \| refuse \| EXCEPTION:=~/closed/ \|<br>\| check \| missing \| EXCEPTION:=~/NO_METHOD_IN_CLASS/ \|<br><br>\| query:invoice.PriceList \|<br>\| --- \|<br>\| sku \| price \|<br>\| pen \| 1.50 \|<br>\| notebook \| 4.00 \|<br><br>\| script \| invoice.Register \|<br>\| --- \| --- \|<br>\| add line; \| pen \| 1 \| 1.50 \|<br>\| check \| total \| 1.50 \| |
| make | GuideInvoice | a test page |
| check | request page | GuideInvoice?test&format=json | 200 |
| ensure | content contains | slim/python/slim.py |
| ensure | content contains | "status":"pass" |
| reject | content contains | "status":"fail" |
| reject | content contains | "status":"error" |
| reject | content contains | "status":"empty" |
| ensure | content contains | "wrong":0 |
| ensure | content contains | "exceptions":0 |

| script | page driver |
| --- | --- |
| given page | GuideGate | with content | &#96;&#96;&#96;agnesse<br>define COMMAND_PATTERN<br>python3 slim/python/slim.py<br>&#96;&#96;&#96;<br><br>&#96;&#96;&#96;agnesse<br>define SLIM_PORT<br>1<br>&#96;&#96;&#96;<br><br>\| Import \|<br>\| --- \|<br>\| slim/python/fixtures \|<br><br>\| sequence:gate.Gate \|<br>\| --- \|<br>\| trials \| 4 \|<br>\| steps \| 1..3 \|<br>\| seed \| 1 \|<br>\| state \| phase=new \|<br>\| command \| when \| next \| result? \| phase? \|<br>\| open \| phase=new \| phase=open \| ok \| open \|<br>\| block \| phase=open \| phase=blocked \| ok \| blocked \|<br>\| release \| phase=open \| phase=released \| ok \| released \|<br>\| release \| phase=blocked \| \| refused \| blocked \|<br><br>\| sequence:gate.Gate \| safe \|<br>\| --- \| --- \|<br>\| trials \| 2 \|<br>\| threads \| 2..2 \|<br>\| prefix \| 0..0 \|<br>\| steps \| 1..1 \|<br>\| seed \| 1 \|<br>\| state \| seats=1 \|<br>\| command \| when \| next \| result? \|<br>\| book \| seats=1 \| seats=0 \| booked \|<br>\| book \| seats=0 \| \| full \| |
| make | GuideGate | a test page |
| check | request page | GuideGate?test&format=json | 200 |
| ensure | content contains | slim/python/slim.py |
| ensure | content contains | "status":"pass" |
| reject | content contains | "status":"fail" |
| reject | content contains | "status":"error" |
| reject | content contains | "status":"empty" |
| ensure | content contains | "wrong":0 |
| ensure | content contains | "exceptions":0 |
