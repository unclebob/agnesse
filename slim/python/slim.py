"""Slim 0.5 server that loads Python fixtures.

A fixture is a class. ``import`` adds a directory to the module search path, or a
module prefix. ``make`` builds an instance. ``call`` looks on that instance, then
on its system under test (``get_sut`` or ``system_under_test``), then on library
instances whose names start with ``library``. ``$symbols`` expand in arguments.
Port ``1`` is stdin and stdout. Any other port is one connection on 127.0.0.1.
"""
import importlib
import inspect
import json
import os
import re
import socket
import sys
import threading
import traceback
from decimal import Decimal

HEADER = b"Slim -- V0.5\n"
VOID = "/__VOID__/"
HANDLES_SYMBOLS = "SLIM_AGENT_FIXTURE_HANDLES_SYMBOLS"
SYMBOL = re.compile(r"\$((?:[^\W\d_][\w]*|`[^`]+`))")
ASSIGN = re.compile(r"\A\s*\$([^\W\d_][\w]*)\s*=\s*\Z")


class SlimFault(Exception):
    def __init__(self, text, stop=False):
        super().__init__(text)
        self.text = text
        self.stop = stop


class Stored:
    def __init__(self, raw, text):
        self.raw = raw
        self.text = text


def fault(body):
    return SlimFault("__EXCEPTION__:message:<<" + body + ">>")


def no_class(name):
    return fault("NO_CLASS " + name)


def no_constructor(name):
    return fault("NO_CONSTRUCTOR " + name)


def no_instance(name):
    return fault("NO_INSTANCE " + name + ".")


def converter_fault(kind):
    return fault("NO_CONVERTER_FOR_ARGUMENT_NUMBER " + kind)


def could_not(name, count, exc):
    trace = "".join(traceback.format_exception(type(exc), exc, exc.__traceback__))
    body = "COULD_NOT_INVOKE_CONSTRUCTOR " + name + "[" + str(count) + "]"
    return SlimFault("__EXCEPTION__:message:<<" + body + ">>\n" + trace)


def malformed(words):
    return fault("MALFORMED_INSTRUCTION " + words_text(words) + ".")


def unknown_op(op):
    return fault("MALFORMED_INSTRUCTION " + op + " ")


def words_text(words):
    return "[" + ",".join(cell_text(word) for word in words) + "]"


def cell_text(word):
    if isinstance(word, list):
        return words_text(word)
    return word if isinstance(word, str) else str(word)


def no_method(owner, method, count):
    name = class_label(owner)
    listing = catalog(owner if isinstance(owner, type) else type(owner))
    body = "NO_METHOD_IN_CLASS No Method " + method + "[" + str(count) + "] in class " + name + ".\n Available methods:\n" + listing
    return fault(body)


def class_label(owner):
    cls = owner if isinstance(owner, type) else type(owner)
    module = cls.__module__
    if module in ("__main__", "builtins"):
        return cls.__qualname__
    return module + "." + cls.__qualname__


def catalog(cls):
    lines = []
    for name, member in inspect.getmembers(cls):
        if name.startswith("_") or not callable(member) or isinstance(member, type):
            continue
        lines.append(describe(name, member))
    return "\n".join(sorted(lines))


def describe(name, func):
    try:
        params = call_parameters(func)
    except (TypeError, ValueError):
        return name + "() -> object"
    rendered = ", ".join(param_label(param) for param in params)
    return name + "(" + rendered + ") -> " + return_label(func)


def param_label(param):
    if param.kind is inspect.Parameter.VAR_POSITIONAL:
        return "*" + param.name
    return param.name + ":" + type_label(param.annotation)


def return_label(func):
    return type_label(inspect.signature(func).return_annotation)


def type_label(annotation):
    if annotation in (inspect.Parameter.empty, inspect.Signature.empty):
        return "object"
    origin = getattr(annotation, "__origin__", None)
    if origin is not None:
        return getattr(origin, "__name__", "object")
    return getattr(annotation, "__name__", "object")


def length_field(size):
    return f"{size:06d}:"


def serialize(value):
    if isinstance(value, list):
        body = length_field(len(value)) + "".join(field(item) for item in value)
        return "[" + body + "]"
    if value is None:
        return "null"
    return str(value)


def field(value):
    text = serialize(value)
    return length_field(len(text)) + text + ":"


def parse(text):
    if text is None or text == "":
        raise SyntaxError("empty")
    value, index = read_list(text, 0)
    if index != len(text):
        raise SyntaxError("trailing")
    return value


def read_list(text, index):
    if at(text, index) != "[":
        raise SyntaxError("open")
    count, index = read_length(text, index + 1)
    items = []
    for _ in range(count):
        size, index = read_length(text, index)
        raw = text[index:index + size]
        index += size
        if at(text, index) != ":":
            raise SyntaxError("colon")
        index += 1
        items.append(maybe_list(raw))
    if at(text, index) != "]":
        raise SyntaxError("close")
    return items, index + 1


def at(text, index):
    if index >= len(text):
        raise SyntaxError("end")
    return text[index]


def read_length(text, index):
    if index + 6 > len(text):
        raise SyntaxError("length")
    chunk = text[index:index + 6]
    if not chunk.isdigit():
        raise SyntaxError("length")
    index += 6
    while index < len(text) and text[index].isdigit():
        chunk += text[index]
        index += 1
    if at(text, index) != ":":
        raise SyntaxError("colon")
    return int(chunk), index + 1


def maybe_list(raw):
    if not raw.startswith("["):
        return raw
    try:
        value, index = read_list(raw, 0)
    except SyntaxError:
        return raw
    if index != len(raw):
        return raw
    return value


def as_text(value):
    if value is None:
        return "null"
    if isinstance(value, bool):
        return "true" if value else "false"
    if isinstance(value, str):
        return value
    if isinstance(value, (list, tuple)):
        return "[" + ", ".join(as_text(item) for item in value) + "]"
    if isinstance(value, dict):
        return json.dumps({str(key): as_text(item) for key, item in value.items()}, ensure_ascii=False)
    return str(value)


def as_wire(value):
    return coded(value, VOID)


def coded(value, none_text):
    if isinstance(value, dict):
        return pairs(value)
    if isinstance(value, (list, tuple)):
        return [coded(item, "null") for item in value]
    if value is None:
        return none_text
    if isinstance(value, bool):
        return "true" if value else "false"
    return as_text(value)


def pairs(mapping):
    return [[as_text(key), coded(item, "null")] for key, item in mapping.items()]


def snake(name):
    chars = []
    for char in name:
        if char.isupper() and chars:
            chars.append("_")
        chars.append(char.lower())
    return "".join(chars)


def swap_first(name):
    if name == "" or not name[0].isalpha():
        return name
    first = name[0]
    flipped = first.lower() if first.isupper() else first.upper()
    return flipped + name[1:]


def method_names(name):
    found = []
    for candidate in (name, snake(name), swap_first(name), snake(swap_first(name))):
        if candidate not in found:
            found.append(candidate)
    return [item for item in found if item]


def swap_dotted(name):
    module, _, cls = name.rpartition(".")
    target = cls if cls != "" else name
    swapped = swap_first(target)
    if module != "" and cls != "":
        return module + "." + swapped
    return swapped


def call_parameters(func):
    params = list(inspect.signature(func).parameters.values())
    if not params:
        return params
    if getattr(func, "__self__", None) is not None:
        return params
    if params[0].name in ("self", "cls"):
        return params[1:]
    return params


def accepts(func, nargs):
    try:
        params = call_parameters(func)
    except (TypeError, ValueError):
        return False
    return arity_accepts(params, nargs)


def arity_accepts(params, nargs):
    required = 0
    optional = 0
    varargs = False
    for param in params:
        kind = param.kind
        if kind is inspect.Parameter.VAR_POSITIONAL:
            varargs = True
        elif kind is inspect.Parameter.KEYWORD_ONLY and param.default is inspect.Parameter.empty:
            return False
        elif kind is inspect.Parameter.VAR_KEYWORD:
            continue
        elif kind is inspect.Parameter.KEYWORD_ONLY:
            continue
        elif param.default is inspect.Parameter.empty:
            required += 1
        else:
            optional += 1
    if varargs:
        return nargs >= required
    return required <= nargs <= required + optional


def function_named(owner, name):
    member = getattr(owner, name, None)
    if not callable(member) or isinstance(member, type):
        return None
    return member


def match(owner, method, nargs):
    for candidate in method_names(method):
        func = function_named(owner, candidate)
        if func is not None and accepts(func, nargs):
            return func
    return None


def under_test(instance):
    getter = getattr(type(instance), "get_sut", None)
    if callable(getter):
        got = getter(instance)
        if got is not None:
            return got
    return attribute_sut(instance)


def attribute_sut(instance):
    for attr in ("system_under_test", "SystemUnderTest"):
        if attr in getattr(instance, "__dict__", {}) or attr in getattr(type(instance), "__dict__", {}):
            value = getattr(instance, attr)
            if not callable(value):
                return value
    return None


def static_method(method, nargs):
    module_name, _, func_name = method.rpartition(".")
    if not module_name:
        return None
    cls = load_dotted(module_name)
    if cls is None:
        return None
    func = static_function(cls, func_name)
    if func is None:
        return None
    if accepts(func, nargs):
        return func
    return None


def static_function(cls, name):
    raw = inspect.getattr_static(cls, name, None)
    if isinstance(raw, staticmethod):
        return raw.__func__
    if isinstance(raw, classmethod):
        return getattr(cls, name)
    return None


def load_dotted(name):
    module_name, _, class_name = name.rpartition(".")
    if not module_name or not class_name:
        return None
    try:
        module = importlib.import_module(module_name)
    except ImportError:
        return None
    member = getattr(module, class_name, None)
    if isinstance(member, type):
        return member
    return None


def annotation_at(params, index):
    chosen = params[index] if index < len(params) else params[-1]
    return chosen.annotation


def convert_args(func, args):
    params = call_parameters(func)
    return [apply_annotation(arg, annotation_at(params, index)) for index, arg in enumerate(args)]


def apply_annotation(value, annotation):
    convert = converter_for(annotation)
    if convert is None:
        return value
    return convert(value)


def converter_for(annotation):
    found = scalar_converter(annotation)
    if found is not None:
        return found
    return collection_converter(annotation)


def scalar_converter(annotation):
    if annotation is int:
        return convert_int
    if annotation is bool:
        return convert_bool
    if annotation is float:
        return convert_float
    if annotation is str:
        return convert_str
    if annotation is Decimal:
        return convert_decimal
    return None


def collection_converter(annotation):
    origin = getattr(annotation, "__origin__", None)
    if annotation is dict or origin is dict:
        return convert_dict
    if annotation is list or origin is list:
        return convert_list
    return None


def convert_int(value):
    if isinstance(value, bool) or not isinstance(value, (int, str)):
        raise converter_fault("int")
    if isinstance(value, int):
        return value
    try:
        return int(value, 10)
    except ValueError as exc:
        raise converter_fault("int") from exc


def convert_bool(value):
    if isinstance(value, bool):
        return value
    if isinstance(value, str) and value.lower() == "true":
        return True
    if isinstance(value, str) and value.lower() == "false":
        return False
    raise converter_fault("bool")


def convert_float(value):
    if isinstance(value, bool) or not isinstance(value, (int, float, str)):
        raise converter_fault("float")
    try:
        return float(value)
    except ValueError as exc:
        raise converter_fault("float") from exc


def convert_str(value):
    if isinstance(value, str):
        return value
    return as_text(value)


def convert_decimal(value):
    try:
        return Decimal(value if isinstance(value, str) else str(value))
    except Exception as exc:
        raise converter_fault("Decimal") from exc


def convert_dict(value):
    return convert_collection(value, dict, "{", "}")


def convert_list(value):
    return convert_collection(value, list, "[", "]")


def convert_collection(value, kind, open_char, close_char):
    if isinstance(value, kind):
        return value
    return json_value(value, open_char, close_char)


def json_value(value, open_char, close_char):
    if not isinstance(value, str):
        raise converter_fault("json")
    text = value.strip()
    if not text.startswith(open_char):
        raise converter_fault(open_char)
    if not text.endswith(close_char):
        raise converter_fault(close_char)
    try:
        return json.loads(text)
    except json.JSONDecodeError as exc:
        raise converter_fault("json") from exc


def construct(cls, args):
    init = cls.__init__
    label = class_label(cls)
    if init is object.__init__:
        if args:
            raise no_constructor(label)
        return cls()
    if not accepts(init, len(args)):
        raise no_constructor(label)
    try:
        converted = convert_args(init, args)
        return cls(*converted)
    except SlimFault:
        raise
    except Exception as exc:
        mapped = map_exception(exc)
        if mapped.stop:
            raise mapped from exc
        raise could_not(label, len(args), exc) from exc


def invoke(func, args):
    return func(*convert_args(func, args))


def control_kind(exc):
    if isinstance(exc, InterruptedError):
        return "suite"
    blob = type(exc).__name__
    if "IgnoreScriptTest" in blob:
        return "script"
    if "IgnoreAllTests" in blob:
        return "all"
    if "StopSuite" in blob:
        return "suite"
    if "StopTest" in blob:
        return "test"
    return ""


def map_exception(exc):
    kind = control_kind(exc)
    if kind == "script":
        return SlimFault("__EXCEPTION__:IGNORE_SCRIPT_TEST:", stop=True)
    if kind == "all":
        return SlimFault("__EXCEPTION__:IGNORE_ALL_TESTS:", stop=True)
    if kind == "test":
        return SlimFault("__EXCEPTION__:ABORT_SLIM_TEST:" + detail(exc), stop=True)
    if kind == "suite":
        return SlimFault("__EXCEPTION__:ABORT_SLIM_SUITE:" + detail(exc), stop=True)
    return SlimFault(generic(exc))


def detail(exc):
    text = str(exc).strip()
    if not text:
        return ""
    return "message:<<" + text + ">>"


def generic(exc):
    text = str(exc).strip() or type(exc).__name__
    trace = "".join(traceback.format_exception(type(exc), exc, exc.__traceback__))
    return "__EXCEPTION__:message:<<" + text + ">>\n" + trace


class LibraryStack:
    def __init__(self, session):
        self.session = session
        self.stack = []

    def push_fixture(self):
        with self.session.lock:
            actor = self.session.instances.get("scriptTableActor")
            if actor is None:
                raise no_instance("scriptTableActor")
            self.stack.append(actor)
        return "OK"

    def pop_fixture(self):
        with self.session.lock:
            if not self.stack:
                raise no_instance("scriptTableActor")
            self.session.instances["scriptTableActor"] = self.stack.pop()
        return "OK"

    def clone_symbol(self, master):
        return master


class Session:
    def __init__(self):
        self.instances = {}
        self.libraries = []
        self.library_names = {}
        self.symbols = {}
        self.prefixes = []
        self.added = []
        self.opt = None
        self.stop = False
        self.lock = threading.RLock()
        helper = LibraryStack(self)
        self.libraries.append(helper)
        self.library_names["SlimHelperLibrary"] = helper

    def close(self):
        with self.lock:
            for path in self.added:
                if path in sys.path:
                    sys.path.remove(path)
            self.added.clear()

    def symbol(self, name):
        stored = self.symbols.get(name)
        if stored is None:
            return None
        if isinstance(stored.raw, str):
            return stored.raw
        return stored.text

    def execute(self, instructions):
        results = []
        for instruction in instructions:
            if self.stop:
                break
            results.append(self.run_one(instruction))
        self.stop = False
        return results

    def run_one(self, instruction):
        identity = instruction_id(instruction)
        if not isinstance(instruction, list):
            return [identity, malformed([instruction]).text]
        try:
            op = operation(instruction)
            handler = HANDLERS.get(op)
            if handler is None:
                raise unknown_op(op)
            return [identity, handler(self, instruction)]
        except SlimFault as caught:
            if caught.stop:
                self.stop = True
            return [identity, caught.text]

    def import_path(self, path):
        with self.lock:
            if os.path.isdir(path):
                self.add_directory(path)
            elif path not in self.prefixes:
                self.prefixes.insert(0, path)

    def add_directory(self, path):
        absolute = os.path.abspath(path)
        if absolute in self.added:
            return
        sys.path.insert(0, absolute)
        self.added.append(absolute)

    def add(self, name, instance):
        if name.startswith("library"):
            self.libraries.append(instance)
            self.library_names[name] = instance
            return
        self.instances[name] = instance

    def find(self, name):
        if name in self.instances:
            return self.instances[name]
        return self.library_names.get(name)

    def resolve(self, name, method, nargs):
        instance = self.find(name)
        found = self.bound_method(instance, method, nargs)
        if found is not None:
            return found
        for lib in reversed(self.libraries):
            if lib is instance:
                continue
            func = match(lib, method, nargs)
            if func is not None:
                return func
        if instance is None:
            raise no_instance(name + "." + method)
        func = static_method(method, nargs)
        if func is not None:
            return func
        raise no_method(instance, method, nargs)

    def bound_method(self, instance, method, nargs):
        if instance is None:
            return None
        func = match(instance, method, nargs)
        if func is not None:
            return func
        sut = under_test(instance)
        if sut is None:
            return None
        if sut is instance:
            return None
        return match(sut, method, nargs)

    def load_class(self, name):
        if not name:
            raise no_class(name)
        for candidate in self.candidates(name):
            found = load_dotted(candidate)
            if found is not None:
                return found
        raise no_class(name)

    def candidates(self, name):
        ordered = []

        def add(item):
            if item not in ordered:
                ordered.append(item)

        add(name)
        add(swap_dotted(name))
        for prefix in self.prefixes:
            add(prefix + "." + name)
            add(prefix + "." + swap_dotted(name))
        return [item for item in ordered if item]

    def replace(self, value):
        if isinstance(value, list):
            return [self.replace(item) for item in value]
        if not isinstance(value, str):
            return value
        if len(value) >= 2 and value[0] == "$" and value[1:] in self.symbols:
            return self.symbols[value[1:]].raw
        if ASSIGN.match(value):
            return ""
        return self.substitute(value)

    def substitute(self, text):
        match = SYMBOL.search(text)
        if match is None:
            return text
        used, stored = self.lookup_symbol(match.group(1))
        if stored is None:
            return text[:match.end()] + self.substitute(text[match.end():])
        rest = text[match.start() + 1 + len(used):]
        return text[:match.start()] + stored.text + self.substitute(rest)

    def lookup_symbol(self, name):
        while name:
            if name in self.symbols:
                return name, self.symbols[name]
            name = name[:-1]
        return "", None

    def remember_result(self, name, raw):
        if name == "":
            return
        text = VOID if raw is None else as_text(raw)
        self.symbols[name] = Stored(raw, text)
        self.note_opt(name)

    def remember_assigned(self, name, value):
        if name == "":
            return
        text = value if isinstance(value, str) else as_text(value)
        self.symbols[name] = Stored(value, text)
        self.note_opt(name)

    def note_opt(self, name):
        if name != HANDLES_SYMBOLS:
            return
        stored = self.symbols.get(name)
        self.opt = compile_opt(None if stored is None else stored.text)

    def skips(self, instance, method):
        if self.opt is None:
            return False
        return self.opt.fullmatch(instance + "." + method) is not None

    def resolve_class(self, cell):
        if len(cell) >= 2 and cell[0] == "$" and cell[1:] in self.symbols:
            raw = self.symbols[cell[1:]].raw
            if not isinstance(raw, str):
                return "", raw
            return raw, None
        return self.substitute(cell), None


def compile_opt(pattern):
    if not pattern:
        return None
    try:
        return re.compile(pattern)
    except re.error:
        return None


def instruction_id(instruction):
    if not isinstance(instruction, list) or not instruction:
        return ""
    if not isinstance(instruction[0], str):
        return ""
    return instruction[0]


def operation(row):
    return word(row, 1).lower()


def word(row, index):
    if not isinstance(row, list) or index >= len(row) or not isinstance(row[index], str):
        raise malformed(row if isinstance(row, list) else [row])
    return row[index]


def args_from(row, index):
    return list(row[index:])


def make(session, row):
    name = word(row, 2)
    class_cell = word(row, 3)
    raw_args = args_from(row, 4)
    with session.lock:
        ready = [session.replace(arg) for arg in raw_args]
        class_name, actor = session.resolve_class(class_cell)
        cls = None if actor is not None else session.load_class(class_name)
    if actor is not None:
        with session.lock:
            session.add(name, actor)
        return "OK"
    instance = construct(cls, ready)
    with session.lock:
        session.add(name, instance)
    return "OK"


def call(session, row):
    return invoke_call(session, row, 2, 3, None)


def call_and_assign(session, row):
    return invoke_call(session, row, 3, 4, word(row, 2))


def invoke_call(session, row, instance_at, method_at, symbol):
    name = word(row, instance_at)
    method = word(row, method_at)
    raw_args = args_from(row, method_at + 1)
    with session.lock:
        ready = list(raw_args) if session.skips(name, method) else [session.replace(arg) for arg in raw_args]
        func = session.resolve(name, method, len(ready))
    try:
        raw = invoke(func, ready)
    except SlimFault:
        raise
    except Exception as exc:
        raise map_exception(exc) from exc
    if symbol is not None:
        with session.lock:
            session.remember_result(symbol, raw)
    return as_wire(raw)


def assign(session, row):
    name = word(row, 2)
    value = word(row, 3)
    with session.lock:
        session.remember_assigned(name, value)
    return "OK"


def import_instruction(session, row):
    session.import_path(word(row, 2))
    return "OK"


def lanes(session, row):
    if len(row) <= 2:
        return "lanes"
    clock = {"n": 0}
    clock_lock = threading.Lock()
    rows = []
    rows_lock = threading.Lock()
    threads = [threading.Thread(target=run_lane, args=(session, group, clock, clock_lock, rows, rows_lock)) for group in row[2:]]
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()
    return rows


def lane_group(group):
    if not isinstance(group, list):
        return None
    if len(group) < 2:
        return None
    if not isinstance(group[1], list):
        return None
    return as_text(group[0]), group[1]


def run_lane(session, group, clock, clock_lock, rows, rows_lock):
    parsed = lane_group(group)
    if parsed is None:
        return
    tag, calls = parsed
    for call_row in calls:
        if not isinstance(call_row, list):
            continue
        started = stamp(clock, clock_lock)
        result = session.run_one(call_row)
        finished = stamp(clock, clock_lock)
        with rows_lock:
            rows.append([tag, result[0], started, finished, result[1]])


def stamp(clock, lock):
    with lock:
        clock["n"] += 1
        return str(clock["n"])


HANDLERS = {
    "make": make,
    "call": call,
    "callandassign": call_and_assign,
    "assign": assign,
    "import": import_instruction,
    "lanes": lanes,
}


def read_exact(incoming, count):
    if count == 0:
        return b""
    chunks = []
    remaining = count
    while remaining:
        chunk = incoming.read(remaining)
        if not chunk:
            return None
        chunks.append(chunk)
        remaining -= len(chunk)
    return b"".join(chunks)


def read_message(incoming):
    prefix = read_exact(incoming, 6)
    if prefix is None:
        return None
    while b":" not in prefix:
        more = read_exact(incoming, 1)
        if more is None:
            return None
        prefix += more
    length_text = prefix[:-1]
    if not length_text.isdigit():
        return None
    body = read_exact(incoming, int(length_text))
    if body is None:
        return None
    return body.decode("utf-8")


def binary(stream):
    buffer = getattr(stream, "buffer", None)
    if buffer is not None:
        return buffer
    return stream


def speak(incoming, outgoing):
    outgoing.write(HEADER)
    outgoing.flush()
    session = Session()
    try:
        while True:
            message = read_message(incoming)
            if message is None or message.lower() == "bye":
                return
            outgoing.write(frame_bytes(answer(session, message)))
            outgoing.flush()
    finally:
        session.close()


def answer(session, message):
    try:
        instructions = parse(message)
    except SyntaxError:
        return [["", malformed([message]).text]]
    return session.execute(instructions)


def frame_bytes(value):
    payload = serialize(value).encode("utf-8")
    return length_field(len(payload)).encode("ascii") + payload


def serve(port):
    server = socket.socket()
    server.bind(("127.0.0.1", port))
    server.listen(8)
    try:
        connection, _ = server.accept()
    finally:
        server.close()
    try:
        speak(connection.makefile("rb"), connection.makefile("wb"))
    finally:
        connection.close()


def validated_port(text):
    number = int(text)
    if number < 0:
        raise ValueError(text)
    return number


def main(argv=None):
    args = list(sys.argv if argv is None else argv)
    if len(args) < 2:
        return 2
    port = args[-1]
    if port == "1":
        speak(binary(sys.stdin), binary(sys.stdout))
        return 0
    try:
        number = validated_port(port)
    except ValueError:
        return 1
    serve(number)
    return 0


if __name__ == "__main__":
    sys.exit(main())
