"""Behavior of the Python Slim 0.5 server: wire, fixtures, symbols, and transports."""
import importlib.util
import io
import os
import socket
import sys
import threading
import unittest
from decimal import Decimal
from pathlib import Path

def project_root():
    """The working directory wins, so a mutation worker is the tree under test."""
    candidate = Path.cwd()
    if (candidate / "slim" / "python" / "slim.py").is_file():
        return candidate
    return Path(__file__).resolve().parents[2]


ROOT = project_root()
FIXTURES = ROOT / "slim" / "python" / "fixtures"


def locate():
    """The copy in the working directory wins, so a mutation worker is the one under test."""
    candidates = [
        Path.cwd() / "slim" / "python" / "slim.py",
        Path.cwd() / "slim.py",
        Path(__file__).resolve().parent / "slim.py",
    ]
    for candidate in candidates:
        if candidate.is_file():
            return candidate
    return candidates[-1]


def load():
    source = locate()
    spec = importlib.util.spec_from_file_location("agnesse_slim", source)
    module = importlib.util.module_from_spec(spec)
    sys.modules["agnesse_slim"] = module
    spec.loader.exec_module(module)
    return module


slim = load()


class Box:
    def __init__(self, label="box"):
        self.label = label

    def echo(self, text):
        return self.label + ":" + text

    def shout(self, text: str) -> str:
        return text.upper()

    def total(self, left: int, right: int) -> int:
        return left + right

    def flag(self, value: bool) -> bool:
        return value

    def scale(self, value: float) -> str:
        return str(value)

    def cents(self, value: Decimal) -> str:
        return str(value)

    def take(self, first, *rest: str):
        return str(first) + "".join(rest)

    def keyed(self, *, name="a"):
        return name

    def strict(self, *, name):
        return name

    def flex(self, **_kwargs):
        return "ok"

    def row(self):
        return {"sku": "pen", "ok": True, "n": None}

    def names(self, items: list[str]) -> str:
        return ",".join(items)

    def quiet(self):
        raise StopTest("")

    def blank(self):
        raise RuntimeError("")

    def Widget(self):
        return "widget"

    def A1(self):
        return "aye"

    def accent(self):
        return {"city": "é"}

    def _hidden(self):
        return "hidden"

    def total_rest(self, first: str, second: str, *rest: int) -> str:
        return first + second + ":" + str(sum(rest))

    def nest(self):
        return [["a", None, True]]

    def pause(self):
        raise InterruptedError("wait")

    def kind(self, record: dict) -> str:
        return str(record.get("kind", ""))

    def join(self, items: list) -> str:
        return ",".join(str(item) for item in items)

    def nothing(self):
        return None

    def boom(self):
        raise RuntimeError("closed")

    def halt(self):
        raise StopTest("halted")

    def halt_suite(self):
        raise StopSuite("suite")

    def ignore_row(self):
        raise IgnoreScriptTest("skip")

    def ignore_all(self):
        raise IgnoreAllTests("skip")

    def actor(self):
        return self

    def same(self, value):
        if value is self:
            return "obj"
        return "text"


class Marker:
    pass


class StopTest(Exception):
    pass


class StopSuite(Exception):
    pass


class IgnoreScriptTest(Exception):
    pass


class IgnoreAllTests(Exception):
    pass


class Counted:
    def __init__(self, n: int):
        self.n = n


class Halt:
    def __init__(self):
        raise StopTest("halted")


class Early:
    def tag(self):
        return "early"


class Late:
    def tag(self):
        return "late"


class Tools:
    @staticmethod
    def echo_static(text):
        return "static " + text

    @classmethod
    def echo_class(cls, text):
        return "static " + text


class Owner:
    def __init__(self):
        self.system_under_test = Box("sut")

    def echo(self, text):
        return "owner:" + text


class Getter:
    def __init__(self):
        self._box = Box("got")

    def get_sut(self):
        return self._box


class SelfSut:
    def get_sut(self):
        return self


class Named:
    def __init__(self):
        self.SystemUnderTest = Box("named")


def install_samples():
    import types
    module = types.ModuleType("samples")
    module.Box = Box
    module.Tools = Tools
    module.Owner = Owner
    module.Getter = Getter
    module.Named = Named
    module.SelfSut = SelfSut
    module.Early = Early
    module.Late = Late
    Box.Marker = Marker
    module.Counted = Counted
    module.Halt = Halt
    for cls in (Box, Tools, Owner, Getter, Named, SelfSut, Early, Late, Counted, Halt):
        cls.__module__ = "samples"
    sys.modules["samples"] = module


def frame(value):
    payload = b"bye" if value == "bye" else slim.serialize(value).encode("utf-8")
    return f"{len(payload):06d}:".encode("ascii") + payload


class WireTest(unittest.TestCase):
    def test_round_trip_of_nested_lists_and_empty(self):
        payload = ["hello", ["a", "b"], ""]
        text = slim.serialize(payload)
        self.assertEqual(payload, slim.parse(text))
        self.assertEqual([], slim.parse(slim.serialize([])))
        self.assertEqual("[000000:]", slim.serialize([]))

    def test_inner_length_is_characters_and_a_broken_list_stays_text(self):
        text = slim.serialize(["é"])
        self.assertIn("000001:é:", text)
        self.assertEqual(["é"], slim.parse(text))
        self.assertEqual(["[not-a-list"], slim.parse(slim.serialize(["[not-a-list"])))

    def test_length_may_use_more_than_six_digits(self):
        self.assertEqual(["abc"], slim.parse("[000001:0000003:abc:]"))

    def test_a_short_or_empty_message_is_rejected(self):
        with self.assertRaises(SyntaxError) as empty:
            slim.parse("")
        self.assertEqual("empty", str(empty.exception))
        with self.assertRaises(SyntaxError) as missing:
            slim.parse(None)
        self.assertEqual("empty", str(missing.exception))
        with self.assertRaises(SyntaxError) as short:
            slim.parse("[123")
        self.assertEqual("length", str(short.exception))
        with self.assertRaises(SyntaxError) as exact:
            slim.parse("[000000")
        self.assertEqual("end", str(exact.exception))
        with self.assertRaises(SyntaxError):
            slim.parse("000001")
        with self.assertRaises(SyntaxError):
            slim.parse("hello")


class SessionTest(unittest.TestCase):
    def setUp(self):
        install_samples()
        self.session = slim.Session()

    def tearDown(self):
        self.session.close()
        sys.modules.pop("samples", None)
        for name in ("invoice", "gate"):
            sys.modules.pop(name, None)

    def test_make_call_and_typed_arguments(self):
        made = self.session.execute([["1", "make", "box", "samples.Box", "pen"]])
        called = self.session.execute([
            ["2", "call", "box", "echo", "red"],
            ["3", "call", "box", "shout", "red"],
            ["4", "call", "box", "total", "2", "3"],
            ["5", "call", "box", "flag", "true"],
            ["6", "call", "box", "flag", "FALSE"],
            ["7", "call", "box", "kind", '{"kind":"id"}'],
            ["8", "call", "box", "join", '["a","b"]'],
            ["9", "call", "box", "nothing"],
            ["10", "CALL", "box", "echo", "hi"],
        ])
        self.assertEqual(["1", "OK"], made[0])
        self.assertEqual("pen:red", called[0][1])
        self.assertEqual("RED", called[1][1])
        self.assertEqual("5", called[2][1])
        self.assertEqual("true", called[3][1])
        self.assertEqual("false", called[4][1])
        self.assertEqual("id", called[5][1])
        self.assertEqual("a,b", called[6][1])
        self.assertEqual("/__VOID__/", called[7][1])
        self.assertEqual("pen:hi", called[8][1])

    def test_missing_class_method_instance_and_constructor(self):
        missing = self.session.execute([["1", "make", "box", "samples.Missing"]])
        self.assertIn("NO_CLASS", missing[0][1])
        self.session.execute([["2", "make", "box", "samples.Box"]])
        method = self.session.execute([["3", "call", "box", "noSuch", "x"]])
        self.assertIn("NO_METHOD_IN_CLASS", method[0][1])
        self.assertIn("No Method noSuch[1] in class samples.Box.", method[0][1])
        self.assertIn("echo(", method[0][1])
        self.assertNotIn("_hidden", method[0][1])
        self.assertNotIn("Marker", method[0][1])
        absent = self.session.execute([["4", "call", "gone", "echo"]])
        self.assertIn("NO_INSTANCE gone.echo.", absent[0][1])
        ctor = self.session.execute([["5", "make", "bad", "samples.Box", "a", "b"]])
        self.assertIn("NO_CONSTRUCTOR", ctor[0][1])
        broken = self.session.execute([["6", "call", "box", "total", "no", "1"]])
        self.assertTrue(broken[0][1].startswith("__EXCEPTION__:message:<<NO_CONVERTER_FOR_ARGUMENT_NUMBER int>>"))

    def test_symbols_assignment_prefix_backtick_and_opt_out(self):
        self.session.execute([["1", "make", "box", "samples.Box", "pen"]])
        assigned = self.session.execute([["2", "callAndAssign", "symbol", "box", "echo", "red"]])
        self.assertEqual("pen:red", assigned[0][1])
        self.assertEqual("pen:red", self.session.symbol("symbol"))
        self.assertEqual("pen:pen:red", self.session.execute([["3", "call", "box", "echo", "$symbol"]])[0][1])
        self.session.execute([["4", "assign", "kept", "yes"]])
        self.assertEqual(
            "pen:pre yes tail $missing",
            self.session.execute([["5", "call", "box", "echo", "pre $kept tail $missing"]])[0][1],
        )
        self.session.execute([["6", "assign", "ab", "YES"], ["7", "assign", "`hello world`", "hi"], ["8", "assign", "", "nope"]])
        self.assertEqual("pen:YESc", self.session.execute([["9", "call", "box", "echo", "$abc"]])[0][1])
        self.assertEqual("YES,c", self.session.execute([["9b", "call", "box", "join", ["$ab", "c"]]])[0][1])
        self.assertEqual("pen:hi", self.session.execute([["10", "call", "box", "echo", "$`hello world`"]])[0][1])
        self.assertEqual("pen:", self.session.execute([["11", "call", "box", "echo", "$name="]])[0][1])
        self.assertEqual("pen:$", self.session.execute([["12", "call", "box", "echo", "$"]])[0][1])
        self.assertEqual("pen:$1no", self.session.execute([["13", "call", "box", "echo", "$1no"]])[0][1])
        self.assertIsNone(self.session.symbol(""))
        self.session.execute([["14", "assign", "SLIM_AGENT_FIXTURE_HANDLES_SYMBOLS", "box\\.echo"]])
        self.assertEqual("pen:$symbol", self.session.execute([["15", "call", "box", "echo", "$symbol"]])[0][1])
        self.assertEqual("PEN:RED", self.session.execute([["16", "call", "box", "shout", "$symbol"]])[0][1])
        self.session.execute([["17", "assign", "SLIM_AGENT_FIXTURE_HANDLES_SYMBOLS", "["]])
        self.assertEqual("pen:pen:red", self.session.execute([["18", "call", "box", "echo", "$symbol"]])[0][1])

    def test_a_symbol_can_hold_an_instance_and_a_class_name(self):
        self.session.execute([
            ["1", "make", "box", "samples.Box", "pen"],
            ["2", "callAndAssign", "actor", "box", "actor"],
        ])
        copied = self.session.execute([["3", "make", "copy", "$actor"]])
        self.assertEqual("OK", copied[0][1])
        self.assertEqual("pen:red", self.session.execute([["4", "call", "copy", "echo", "red"]])[0][1])
        self.session.execute([["5", "assign", "cls", "samples.Box"]])
        self.assertEqual("OK", self.session.execute([["6", "make", "other", "$cls", "ink"]])[0][1])
        self.assertEqual("ink:red", self.session.execute([["7", "call", "other", "echo", "red"]])[0][1])

    def test_libraries_sut_and_static_methods(self):
        self.session.execute([
            ["1", "make", "libraryEarly", "samples.Early"],
            ["2", "make", "libraryLate", "samples.Late"],
            ["3", "make", "owner", "samples.Owner"],
            ["4", "make", "getter", "samples.Getter"],
            ["5", "make", "named", "samples.Named"],
        ])
        self.assertEqual("late", self.session.execute([["6", "call", "owner", "tag"]])[0][1])
        self.assertEqual("owner:red", self.session.execute([["7", "call", "owner", "echo", "red"]])[0][1])
        self.assertEqual("got:red", self.session.execute([["8", "call", "getter", "echo", "red"]])[0][1])
        self.assertEqual("named:red", self.session.execute([["9", "call", "named", "echo", "red"]])[0][1])
        self.assertEqual("static hi", self.session.execute([["10", "call", "owner", "samples.Tools.echo_static", "hi"]])[0][1])
        self.assertIn("NO_METHOD", self.session.execute([["11", "call", "owner", "samples.Tools.echo_static", "hi", "extra"]])[0][1])

    def test_exceptions_stop_the_rest_of_the_batch_only(self):
        self.session.execute([["1", "make", "box", "samples.Box"]])
        batch = self.session.execute([
            ["2", "call", "box", "boom"],
            ["3", "call", "box", "halt"],
            ["4", "call", "box", "echo", "after"],
        ])
        self.assertEqual(2, len(batch))
        self.assertIn("closed", batch[0][1])
        self.assertTrue(batch[0][1].startswith("__EXCEPTION__:"))
        self.assertIn("ABORT_SLIM_TEST:", batch[1][1])
        self.assertIn("halted", batch[1][1])
        nxt = self.session.execute([["5", "call", "box", "echo", "next"]])
        self.assertEqual("box:next", nxt[0][1])
        suite = self.session.execute([["6", "call", "box", "halt_suite"], ["7", "call", "box", "echo", "x"]])
        self.assertEqual(1, len(suite))
        self.assertIn("ABORT_SLIM_SUITE:", suite[0][1])
        ignored = self.session.execute([["8", "call", "box", "ignore_row"], ["8b", "call", "box", "echo", "later"]])
        self.assertEqual(["__EXCEPTION__:IGNORE_SCRIPT_TEST:"], [row[1] for row in ignored])
        all_tests = self.session.execute([["9", "call", "box", "ignore_all"], ["9b", "call", "box", "echo", "later"]])
        self.assertEqual(["__EXCEPTION__:IGNORE_ALL_TESTS:"], [row[1] for row in all_tests])

    def test_malformed_instructions_and_an_import_prefix(self):
        bad = self.session.execute([["1", "nope"], ["2", "call"], "nope"])
        self.assertIn("MALFORMED_INSTRUCTION nope", bad[0][1])
        self.assertIn("MALFORMED_INSTRUCTION", bad[1][1])
        self.assertEqual(3, len(bad))
        self.assertEqual("OK", self.session.execute([["3", "import", "samples"]])[0][1])
        self.assertEqual("OK", self.session.execute([["4", "make", "box", "Box", "pen"]])[0][1])
        self.assertEqual("pen:red", self.session.execute([["5", "call", "box", "Echo", "red"]])[0][1])

    def test_constructor_failure_and_the_helper_library(self):
        class Boom:
            def __init__(self):
                raise RuntimeError("ctor")

        sys.modules["samples"].Boom = Boom
        failed = self.session.execute([["1", "make", "boom", "samples.Boom"]])
        self.assertIn("COULD_NOT_INVOKE_CONSTRUCTOR", failed[0][1])
        self.session.execute([["2", "make", "scriptTableActor", "samples.Box", "pen"]])
        pushed = self.session.execute([["3", "call", "SlimHelperLibrary", "pushFixture"]])
        self.assertEqual("OK", pushed[0][1])
        self.session.execute([["4", "make", "scriptTableActor", "samples.Box", "ink"]])
        self.session.execute([["5", "call", "SlimHelperLibrary", "popFixture"]])
        self.assertEqual("pen:red", self.session.execute([["6", "call", "scriptTableActor", "echo", "red"]])[0][1])
        cloned = self.session.execute([["7", "call", "SlimHelperLibrary", "cloneSymbol", "token"]])
        self.assertEqual("token", cloned[0][1])
        empty = self.session.execute([["8", "call", "SlimHelperLibrary", "popFixture"]])
        self.assertIn("NO_INSTANCE", empty[0][1])

    def test_query_rows_and_the_shop_fixtures(self):
        self.session.import_path(str(FIXTURES))
        self.assertEqual("OK", self.session.execute([["0", "make", "empty", "invoice.Invoice"]])[0][1])
        self.session.execute([["0a", "call", "empty", "setPrice", "2.00"]])
        self.assertEqual("0.00", self.session.execute([["0b", "call", "empty", "line"]])[0][1])
        self.session.execute([
            ["1", "make", "bill", "invoice.Invoice"],
            ["2", "call", "bill", "setSku", "pen"],
            ["3", "call", "bill", "setQty", "2"],
            ["4", "call", "bill", "setPrice", "1.50"],
        ])
        self.assertEqual("3.00", self.session.execute([["5", "call", "bill", "line"]])[0][1])
        self.session.execute([["6", "call", "bill", "execute"]])
        rows = self.session.execute([["7", "call", "bill", "query"]])[0][1]
        self.assertEqual([[["sku", "pen"], ["qty", "2"], ["price", "1.50"]]], rows)
        self.session.execute([["8", "make", "library1", "invoice.Tax", "0.20"]])
        self.assertEqual("0.60", self.session.execute([["9", "call", "bill", "taxOn", "3.00"]])[0][1])
        self.session.execute([
            ["10", "make", "till", "invoice.Register"],
            ["11", "call", "till", "addLine", "pen", "1", "1.50"],
        ])
        self.assertEqual("1.50", self.session.execute([["12", "call", "till", "total"]])[0][1])
        self.assertEqual("pen", self.session.execute([["12b", "call", "bill", "echo", "pen"]])[0][1])
        self.assertEqual("id", self.session.execute([["12c", "call", "bill", "kind", '{"kind":"id"}']])[0][1])
        self.assertIn("closed", self.session.execute([["12d", "call", "bill", "refuse"]])[0][1])
        prices = self.session.execute([["13", "make", "list", "invoice.PriceList"], ["14", "call", "list", "query"]])
        self.assertEqual("OK", prices[0][1])
        self.assertEqual("pen", prices[1][1][0][0][1])
        self.assertEqual("4.00", prices[1][1][1][1][1])

    def test_relative_fixture_import(self):
        previous = os.getcwd()
        os.chdir(ROOT)
        try:
            self.assertEqual("OK", self.session.execute([["1", "import", "slim/python/fixtures"]])[0][1])
            self.assertEqual("OK", self.session.execute([["2", "make", "gate", "gate.Gate"]])[0][1])
            self.assertEqual("ok", self.session.execute([["3", "call", "gate", "open"]])[0][1])
            self.assertEqual("open", self.session.execute([["4", "call", "gate", "phase"]])[0][1])
            self.assertEqual("ok", self.session.execute([["4b", "call", "gate", "block"]])[0][1])
            self.assertEqual("false", self.session.execute([["4c", "call", "gate", "released"]])[0][1])
            self.session.execute([["4d", "make", "again", "gate.Gate"]])
            self.assertEqual("ok", self.session.execute([["5", "call", "again", "open"]])[0][1])
            self.assertEqual("ok", self.session.execute([["5b", "call", "again", "release"]])[0][1])
            self.assertEqual("released", self.session.execute([["6", "call", "again", "phase"]])[0][1])
            self.assertEqual("refused", self.session.execute([["7", "call", "again", "release"]])[0][1])
        finally:
            os.chdir(previous)

    def test_edges_of_conversion_symbols_and_the_wire(self):
        self.session.execute([["1", "make", "box", "samples.Box"]])
        self.assertEqual("1.5", self.session.execute([["2", "call", "box", "scale", "1.5"]])[0][1])
        self.assertIn("NO_CONVERTER", self.session.execute([["3", "call", "box", "scale", "no"]])[0][1])
        self.assertIn("NO_CONVERTER", self.session.execute([["4", "call", "box", "scale", "true"]])[0][1])
        self.assertEqual("1.50", self.session.execute([["5", "call", "box", "cents", "1.50"]])[0][1])
        self.assertIn("NO_CONVERTER", self.session.execute([["6", "call", "box", "cents", "nope"]])[0][1])
        self.assertEqual("a", self.session.execute([["7", "call", "box", "take", "a"]])[0][1])
        self.assertEqual("abc", self.session.execute([["7a", "call", "box", "take", "a", "b", "c"]])[0][1])
        self.assertEqual("ab:7", self.session.execute([["7c", "call", "box", "total_rest", "a", "b", "3", "4"]])[0][1])
        self.assertEqual("widget", self.session.execute([["7d", "call", "box", "widget"]])[0][1])
        self.assertEqual("aye", self.session.execute([["7d2", "call", "box", "a1"]])[0][1])
        self.assertIn("NO_METHOD", self.session.execute([["7d3", "call", "box", ""]])[0][1])
        self.session.execute([["7d4", "callAndAssign", "x", "box", "actor"]])
        self.assertEqual("obj", self.session.execute([["7d5", "call", "box", "same", "$x"]])[0][1])
        self.assertEqual("OK", self.session.execute([["7d5b", "make", "clone", "$x"]])[0][1])
        self.session.execute([["7d6", "assign", "ello", "samples.Box"]])
        self.assertIn("NO_CLASS", self.session.execute([["7d5c", "make", "nope", "hello"]])[0][1])
        self.session.execute([["7d7", "callAndAssign", "city", "box", "accent"]])
        self.assertEqual("box:hello", self.session.execute([["7d8", "call", "box", "echo", "hello"]])[0][1])
        self.assertIn("é", self.session.symbol("city"))
        self.assertNotIn("\\u00e9", self.session.symbol("city"))
        self.assertIn("NO_METHOD", self.session.execute([["7e", "call", "box", "Marker"]])[0][1])
        self.assertEqual("a,b", self.session.execute([["7b", "call", "box", "names", ["a", "b"]]])[0][1])
        self.assertEqual("a", self.session.execute([["8", "call", "box", "keyed"]])[0][1])
        self.assertEqual("ok", self.session.execute([["9", "call", "box", "flex"]])[0][1])
        self.assertIn("NO_METHOD", self.session.execute([["10", "call", "box", "strict", "x"]])[0][1])
        self.assertIn("NO_METHOD", self.session.execute([["11", "call", "box", "1no"]])[0][1])
        nested = self.session.execute([["12", "callAndAssign", "nested", "box", "nest"]])[0][1]
        self.assertEqual([["a", "null", "true"]], nested)
        record = self.session.execute([["13", "callAndAssign", "record", "box", "row"]])[0][1]
        self.assertEqual(["sku", "pen"], record[0])
        self.session.execute([["14", "callAndAssign", "flag", "box", "flag", "true"]])
        self.assertEqual("true", self.session.execute([["15", "call", "box", "flag", "$flag"]])[0][1])
        self.assertIn("NO_CONVERTER", self.session.execute([["15b", "call", "box", "scale", "$flag"]])[0][1])
        self.session.execute([["16", "callAndAssign", "sum", "box", "total", "2", "3"]])
        self.assertEqual("6", self.session.execute([["17", "call", "box", "total", "$sum", "1"]])[0][1])
        self.assertIn("NO_CONVERTER", self.session.execute([["18", "call", "box", "total", "$flag", "1"]])[0][1])
        self.session.execute([["19", "callAndAssign", "empty", "box", "nothing"]])
        self.assertEqual("NULL", self.session.execute([["20", "call", "box", "shout", "$empty"]])[0][1])
        self.assertEqual("", self.session.execute([["20b", "call", "box", "kind", "$record"]])[0][1])
        self.assertIn("NO_CONVERTER", self.session.execute([["21", "call", "box", "kind", "[1]"]])[0][1])
        self.assertIn("NO_CONVERTER", self.session.execute([["22", "call", "box", "kind", "nope"]])[0][1])
        self.assertIn("}", self.session.execute([["23", "call", "box", "kind", "{nope"]])[0][1])
        self.assertIn("json", self.session.execute([["23b", "call", "box", "kind", "{bad}"]])[0][1])
        self.assertEqual("5,z", self.session.execute([["24", "call", "box", "join", ["$sum", "z"]]])[0][1])
        self.assertEqual("5,z", self.session.execute([["24b", "call", "box", "join", [5, "z"]]])[0][1])
        self.assertIn("NO_CONVERTER", self.session.execute([["24c", "call", "box", "kind", "$sum"]])[0][1])
        self.assertIn("NO_CONVERTER", self.session.execute([["25", "call", "box", "flag", "yes"]])[0][1])
        suite = self.session.execute([["26", "call", "box", "pause"], ["27", "call", "box", "echo", "x"]])
        self.assertIn("ABORT_SLIM_SUITE:", suite[0][1])
        self.assertEqual(1, len(suite))
        self.session.execute([["28", "callAndAssign", "", "box", "echo", "z"]])
        self.assertIsNone(self.session.symbol(""))
        self.session.execute([["29", "assign", "SLIM_AGENT_FIXTURE_HANDLES_SYMBOLS", ""]])
        self.assertIn("NO_INSTANCE", self.session.execute([["30", "call", "SlimHelperLibrary", "pushFixture"]])[0][1])
        self.session.import_path(str(FIXTURES))
        self.session.import_path(str(FIXTURES))
        self.assertIn("NO_CLASS", self.session.execute([["31", "make", "blank", ""]])[0][1])
        self.assertIn("NO_CONSTRUCTOR", self.session.execute([["32", "make", "prices", "invoice.PriceList", "x"]])[0][1])
        self.assertIn("NO_CONVERTER", self.session.execute([["33", "make", "counted", "samples.Counted", "no"]])[0][1])
        halted = self.session.execute([["34", "make", "halt", "samples.Halt"]])
        self.assertIn("ABORT_SLIM_TEST:", halted[0][1])
        quiet = self.session.execute([["34b", "call", "box", "quiet"]])
        self.assertEqual("__EXCEPTION__:ABORT_SLIM_TEST:", quiet[0][1])
        blank = self.session.execute([["34g", "call", "box", "blank"]])
        self.assertIn("message:<<RuntimeError>>", blank[0][1])
        self.assertIn("NO_CLASS", self.session.execute([["34c", "make", "none", "NotAClass"]])[0][1])
        self.assertIn("NO_METHOD", self.session.execute([["34d", "call", "box", "missingmod.Missing.nope"]])[0][1])
        self.session.execute([["34e", "make", "self", "samples.SelfSut"]])
        self.assertIn("NO_METHOD", self.session.execute([["34e2", "call", "self", "missing"]])[0][1])
        self.session.execute([["34e3", "make", "libraryBox", "samples.Box"]])
        self.assertIn("NO_METHOD", self.session.execute([["34f", "call", "libraryBox", "strict"]])[0][1])
        self.assertIn("NO_METHOD", self.session.execute([["35", "call", "box", "samples.Missing.nope"]])[0][1])
        self.assertIn("NO_METHOD", self.session.execute([["36", "call", "box", "samples.Tools.nope"]])[0][1])
        self.assertEqual("static hi", self.session.execute([["37", "call", "box", "samples.Tools.echo_class", "hi"]])[0][1])
        nested_id = self.session.execute([["38", ["nested"], "call"]])
        self.assertEqual("38", nested_id[0][0])
        self.assertIn("MALFORMED_INSTRUCTION", nested_id[0][1])
        blank_row = self.session.execute([[]])
        self.assertEqual("", blank_row[0][0])
        plain = self.session.execute(["nope"])
        self.assertEqual("", plain[0][0])
        number_id = self.session.execute([[[1], "call"]])
        self.assertEqual("", number_id[0][0])
        with self.assertRaises(SyntaxError):
            slim.parse(slim.serialize([]) + "x")
        with self.assertRaises(SyntaxError):
            slim.parse("[000000:")
        with self.assertRaises(SyntaxError):
            slim.parse("[000000:x")
        with self.assertRaises(SyntaxError):
            slim.parse("[123")
        with self.assertRaises(SyntaxError):
            slim.parse("[000001:000001:a]")
        with self.assertRaises(SyntaxError):
            slim.parse("[000001:000001x")
        with self.assertRaises(SyntaxError):
            slim.parse("[000001:000005:ab")
        self.assertEqual("null", slim.serialize(None))
        self.assertEqual(["[000000:]x"], slim.parse(slim.serialize(["[000000:]x"])))
        self.assertEqual("true", self.session.symbol("flag"))
        import types
        decoy = types.ModuleType("decoy")

        class Decoy:
            def __init__(self, label="decoy"):
                self.label = label

            def echo(self, text):
                return "decoy:" + text

        decoy.Box = Decoy
        sys.modules["decoy"] = decoy
        self.session.execute([["p1", "import", "decoy"], ["p2", "import", "samples"]])
        shadowed = self.session.execute([["p3", "make", "shadow", "Box", "pen"], ["p4", "call", "shadow", "echo", "red"]])
        self.assertEqual("pen:red", shadowed[1][1])
        self.assertEqual("OK", self.session.execute([["p5", "make", "lower", "box"]])[0][1])
        import tempfile
        first = Path(tempfile.mkdtemp())
        second = Path(tempfile.mkdtemp())
        (first / "shade.py").write_text("class Shade:\n    def name(self):\n        return 'one'\n", encoding="utf-8")
        (second / "shade.py").write_text("class Shade:\n    def name(self):\n        return 'two'\n", encoding="utf-8")
        sys.modules.pop("shade", None)
        self.session.import_path(str(first))
        self.session.import_path(str(second))
        named = self.session.execute([["s1", "make", "shade", "shade.Shade"], ["s2", "call", "shade", "name"]])
        self.assertEqual("two", named[1][1])
        early = Path(tempfile.mkdtemp())
        late = Path(tempfile.mkdtemp())
        (early / "shade.py").write_text("class Shade:\n    def name(self):\n        return 'early'\n", encoding="utf-8")
        (late / "shade.py").write_text("class Shade:\n    def name(self):\n        return 'late'\n", encoding="utf-8")
        sys.path.insert(0, str(early))
        sys.modules.pop("shade", None)
        try:
            self.session.import_path(str(late))
            ordered = self.session.execute([["s3", "make", "later", "shade.Shade"], ["s4", "call", "later", "name"]])
            self.assertEqual("late", ordered[1][1])
        finally:
            if str(early) in sys.path:
                sys.path.remove(str(early))
        self.assertEqual("OK", self.session.execute([["c1", "make", "lower", "invoice.invoice"]])[0][1])
        def bad_sig():
            return None
        bad_sig.__signature__ = "nope"
        Box.bad = staticmethod(bad_sig)
        self.assertIn("NO_METHOD", self.session.execute([["39", "call", "box", "bad"]])[0][1])

    def test_lanes_run_threads_and_the_safe_seat_does_not_double_book(self):
        probe = self.session.execute([["0", "lanes"]])
        self.assertEqual("lanes", probe[0][1])
        self.session.execute([
            ["1", "make", "safe", "samples.Box"],
        ])
        sys.modules["samples"].Gate = load_gate()
        self.session.execute([
            ["2", "make", "safeSeat", "samples.Gate", "safe"],
            ["3", "make", "racySeat", "samples.Gate", "racy"],
        ])
        safe = self.session.execute([[
            "4", "lanes",
            ["a", [["5", "call", "safeSeat", "book"]]],
            ["b", [["6", "call", "safeSeat", "book"]]],
        ]])[0][1]
        self.assertEqual({"booked", "full"}, {row[4] for row in safe})
        self.assertEqual({"a", "b"}, {row[0] for row in safe})
        self.assertEqual({"5", "6"}, {row[1] for row in safe})
        self.assertIn("1", [row[2] for row in safe])
        self.assertTrue(all(int(row[2]) < int(row[3]) for row in safe))
        racy = self.session.execute([[
            "7", "lanes",
            ["a", [["8", "call", "racySeat", "book"]]],
            ["b", [["9", "call", "racySeat", "book"]]],
        ]])[0][1]
        self.assertEqual(["booked", "booked"], sorted(row[4] for row in racy))
        self.assertTrue(overlaps(racy))
        self.assertEqual("full", self.session.execute([["9b", "call", "racySeat", "book"]])[0][1])
        skipped = self.session.execute([["10", "lanes", "nope", ["only"], ["a", "nope"], ["b", ["nope"]]]])
        self.assertEqual([], skipped[0][1])


def load_gate():
    spec = importlib.util.spec_from_file_location("gate_fixture", FIXTURES / "gate.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module.Gate


def overlaps(rows):
    spans = sorted((int(row[2]), int(row[3])) for row in rows)
    return spans[0][1] > spans[1][0]


class TransportTest(unittest.TestCase):
    def test_stdio_answers_and_bye_ends_the_session(self):
        instructions = [["1", "make", "box", "samples.Box", "pen"], ["2", "call", "box", "echo", "red"]]
        install_samples()
        try:
            incoming = frame(instructions) + frame("BYE") + frame([["3", "call", "box", "echo", "no"]])
            outgoing = io.BytesIO()
            slim.speak(io.BytesIO(incoming), outgoing)
            text = outgoing.getvalue().decode("utf-8")
            self.assertTrue(text.startswith("Slim -- V0.5\n"))
            body = text.split("\n", 1)[1]
            length = int(body[:6])
            payload = body[7:7 + length]
            self.assertEqual([["1", "OK"], ["2", "pen:red"]], slim.parse(payload))
            self.assertNotIn("no", text)
        finally:
            sys.modules.pop("samples", None)

    def test_a_socket_serves_one_connection(self):
        install_samples()
        probe = socket.socket()
        probe.bind(("127.0.0.1", 0))
        port = probe.getsockname()[1]
        probe.close()
        done = threading.Event()

        def serve():
            try:
                slim.serve(port)
            finally:
                done.set()

        thread = threading.Thread(target=serve)
        thread.start()
        client = socket.socket()
        try:
            connect(client, port)
            header = read_line(client)
            self.assertEqual("Slim -- V0.5\n", header)
            client.sendall(frame([["1", "make", "box", "samples.Box", "pen"], ["2", "call", "box", "echo", "red"]]))
            message = read_frame(client)
            self.assertEqual([["1", "OK"], ["2", "pen:red"]], slim.parse(message))
            client.sendall(frame("bye"))
        finally:
            client.close()
            thread.join(timeout=5)
            sys.modules.pop("samples", None)
        self.assertTrue(done.is_set())

    def test_main_uses_stdio_for_port_1_and_rejects_a_bad_port(self):
        install_samples()
        incoming = frame([["1", "make", "box", "samples.Box", "pen"]]) + frame("bye")
        stdout = io.BytesIO()
        try:
            code = drive_main(["slim.py", "1"], io.BytesIO(incoming), stdout)
            self.assertEqual(0, code)
            self.assertIn(b"Slim -- V0.5\n", stdout.getvalue())
            self.assertEqual(2, slim.main(["slim.py"]))
            self.assertEqual(1, slim.main(["slim.py", "nope"]))
            self.assertEqual(1, slim.main(["slim.py", "-3"]))
            self.assertEqual(0, slim.validated_port("0"))
            self.assertEqual(4, slim.validated_port("4"))
        finally:
            sys.modules.pop("samples", None)

    def test_a_truncated_stream_stops_after_the_header(self):
        outgoing = io.BytesIO()
        slim.speak(io.BytesIO(b"000003:ab"), outgoing)
        self.assertEqual(b"Slim -- V0.5\n", outgoing.getvalue())
        empty = io.BytesIO()
        slim.speak(io.BytesIO(b""), empty)
        self.assertEqual(b"Slim -- V0.5\n", empty.getvalue())
        digits = io.BytesIO()
        slim.speak(io.BytesIO(b"zzzzzz:"), digits)
        self.assertEqual(b"Slim -- V0.5\n", digits.getvalue())
        short = io.BytesIO()
        slim.speak(io.BytesIO(b"000003"), short)
        self.assertEqual(b"Slim -- V0.5\n", short.getvalue())
        broken = io.BytesIO()
        slim.speak(io.BytesIO(frame("hello")), broken)
        blank = io.BytesIO()
        slim.speak(io.BytesIO(b"000000:"), blank)
        self.assertIn(b"MALFORMED_INSTRUCTION", blank.getvalue())
        self.assertIn(b"MALFORMED_INSTRUCTION", broken.getvalue())
        wrapped = type("Wrap", (), {})()
        wrapped.buffer = io.BytesIO()
        self.assertIs(wrapped.buffer, slim.binary(wrapped))

    def test_main_serves_a_port_and_the_script_entry_rejects_no_port(self):
        import runpy
        probe = socket.socket()
        probe.bind(("127.0.0.1", 0))
        port = probe.getsockname()[1]
        probe.close()
        done = threading.Event()

        returned = []

        def launch():
            try:
                returned.append(slim.main(["slim.py", "flag", str(port)]))
            finally:
                done.set()

        thread = threading.Thread(target=launch)
        thread.start()
        client = socket.socket()
        try:
            connect(client, port)
            self.assertEqual("Slim -- V0.5\n", read_line(client))
            client.sendall(frame("bye"))
        finally:
            client.close()
            thread.join(timeout=5)
        self.assertTrue(done.is_set())
        self.assertEqual([0], returned)
        with self.assertRaises(SystemExit) as caught:
            saved = sys.argv
            sys.argv = ["slim.py"]
            try:
                runpy.run_path(str(locate()), run_name="__main__")
            finally:
                sys.argv = saved
        self.assertEqual(2, caught.exception.code)


def drive_main(argv, stdin, stdout):
    saved = sys.argv, sys.stdin, sys.stdout
    try:
        sys.argv = argv
        sys.stdin = stdin
        sys.stdout = stdout
        return slim.main()
    finally:
        sys.argv, sys.stdin, sys.stdout = saved


def connect(client, port):
    for _ in range(50):
        try:
            client.connect(("127.0.0.1", port))
            return
        except ConnectionRefusedError:
            threading.Event().wait(0.02)
    client.connect(("127.0.0.1", port))


def read_line(client):
    data = b""
    while not data.endswith(b"\n"):
        data += client.recv(1)
    return data.decode("utf-8")


def read_frame(client):
    prefix = b""
    while b":" not in prefix:
        prefix += client.recv(1)
    length = int(prefix[:-1])
    data = b""
    while len(data) < length:
        data += client.recv(length - len(data))
    return data.decode("utf-8")


class ShopNumbers(unittest.TestCase):
    def test_money_quantizes_to_cents(self):
        spec = importlib.util.spec_from_file_location("invoice_fixture", FIXTURES / "invoice.py")
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        bill = module.Invoice()
        bill.add_line("pen", "2", "1.50")
        bill.add_line("notebook", "1", "4.00")
        self.assertEqual("7.00", bill.total())
        self.assertEqual(Decimal("0.20"), module.Tax("0.20").rate)


if __name__ == "__main__":
    unittest.main()
