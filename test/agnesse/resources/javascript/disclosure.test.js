const assert = require("node:assert/strict");
const { spawn } = require("node:child_process");
const { EventEmitter } = require("node:events");
const fs = require("fs");
const http = require("http");
const os = require("os");
const path = require("path");
const test = require("node:test");

const CHROME_CANDIDATES = [
  "google-chrome",
  "google-chrome-stable",
  "chromium",
  "chromium-browser",
  "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
  "/Applications/Chromium.app/Contents/MacOS/Chromium",
];

// Mutation workers overlay the source through the working directory.
const root = process.cwd();
const scriptPath = path.join(root, "src/agnesse/resources/javascript/agnesse.js");
const cssPath = path.join(root, "src/agnesse/resources/css/agnesse.css");

function symbolEvent() {
  return JSON.stringify({
    event: "table-done",
    path: "Suite.Child",
    block: {
      name: "script",
      rows: [{ cells: [
        {
          status: "symbol",
          symbol: "C1",
          expected: "$C1=",
          value: "{\"status\":\"rejected\",\"reason\":\"a < b\"}",
        },
        { value: "prefix $A->[1] and $B->[[x]]" },
        { symbol: "SECRET_token", value: "hidden" },
      ] }],
    },
  });
}

function pageHtml() {
  return `<!DOCTYPE html>
<html><head><link rel="stylesheet" href="/agnesse.css"></head><body>
<div id="test-results"></div>
<script id="agnesse-events" type="text/plain">
{"event":"page-started","path":"Suite.Child"}
{"event":"table-done","path":"Suite.Child","origin":"SetUp","originPath":"Suite.SetUp","block":{"name":"import","status":"pass","rows":[{"cells":[{"status":"pass","expected":"x"}]}]}}
${symbolEvent()}
</script>
<details class="agnesse-section agnesse-include" id="static">
<summary><button type="button" class="disclosure" aria-expanded="false">&gt;</button><a href="Page">Page</a></summary>
<p>static</p>
</details>
<script src="/agnesse.js"></script>
</body></html>`;
}

function applyScript(event) {
  return `<script>AgNesseResults.apply(${JSON.stringify(event)});</script>`;
}

function streamedPageHtml() {
  const events = [
    { event: "page-started", path: "Suite.Child" },
    {
      event: "table-done",
      path: "Suite.Child",
      origin: "SetUp",
      originPath: "Suite.SetUp",
      block: {
        name: "script",
        status: "pass",
        rows: [{ cells: [{ value: "do thing" }], scenario: {
          status: "pass",
          blocks: [{ name: "script", status: "pass", rows: [{ cells: [
            { status: "pass", actual: "ok", expected: "ok" },
          ] }] }],
        } }],
      },
    },
    {
      event: "table-done",
      path: "Suite.Child",
      origin: "TearDown",
      originPath: "Suite.TearDown",
      block: { name: "script", status: "pass", rows: [{ cells: [{ status: "pass", expected: "torn down" }] }] },
    },
    {
      event: "table-done",
      path: "Suite.Child",
      origin: "ScenarioLibrary",
      originPath: "Suite.ScenarioLibrary",
      block: { name: "scenario", status: "pass", rows: [{ cells: [{ value: "library step" }] }] },
    },
    {
      event: "table-done",
      path: "Suite.Child",
      origin: "Included",
      originPath: "Suite.Included",
      block: { name: "script", status: "pass", rows: [{ cells: [{ status: "pass", expected: "included page" }] }] },
    },
    {
      event: "table-done",
      path: "Suite.Child",
      block: {
        name: "script",
        rows: [{ cells: [{ value: "page scenario" }], scenario: {
          status: "fail",
          blocks: [{ name: "script", status: "fail", rows: [{ cells: [
            { status: "fail", actual: "no", expected: "yes" },
          ] }] }],
        } }],
      },
    },
  ];
  return `<!DOCTYPE html>
<html><head>
<link rel="stylesheet" href="/agnesse.css">
<script src="/agnesse.js"></script>
</head><body>
<div id="test-results"></div>
${events.map(applyScript).join("\n")}
</body></html>`;
}

function listen(server) {
  return new Promise((resolve) => {
    server.listen(0, "127.0.0.1", () => resolve(server.address().port));
  });
}

function startServer(dir) {
  const server = http.createServer((req, res) => {
    const name = req.url.split("?")[0];
    const file = name === "/" ? path.join(dir, "index.html") : path.join(dir, name.slice(1));
    fs.readFile(file, (error, body) => {
      if (error) {
        res.writeHead(404);
        res.end();
        return;
      }
      res.writeHead(200);
      res.end(body);
    });
  });
  return listen(server).then((port) => ({ server, port }));
}

function executable(file) {
  try {
    fs.accessSync(file, fs.constants.X_OK);
    return true;
  } catch (error) {
    return false;
  }
}

function chromeOnPath(name) {
  const dirs = (process.env.PATH || "").split(path.delimiter).filter(Boolean);
  for (const dir of dirs) {
    const full = path.join(dir, name);
    if (executable(full)) return full;
  }
  return "";
}

function findChrome(candidates = CHROME_CANDIDATES) {
  for (const candidate of candidates) {
    if (path.isAbsolute(candidate)) {
      if (executable(candidate)) return candidate;
    } else {
      const found = chromeOnPath(candidate);
      if (found) return found;
    }
  }
  return "";
}

function missingChromeMessage(candidates = CHROME_CANDIDATES) {
  return `No Chrome binary found. Looked for ${candidates.join(", ")}.`;
}

// A binary that cannot be spawned emits error and never exit. Do not wait on that event.
function stopChild(child, timeoutMs = 2000) {
  return new Promise((resolve) => {
    let settled = false;
    const finished = () => {
      if (settled) return;
      settled = true;
      clearTimeout(timer);
      resolve();
    };
    const timer = setTimeout(finished, timeoutMs);
    child.once("exit", finished);
    try {
      child.kill("SIGKILL");
    } catch (error) {
      finished();
      return;
    }
    if (child.exitCode != null || child.signalCode != null) finished();
  });
}

function debuggingPort(dir) {
  const file = path.join(dir, "profile", "DevToolsActivePort");
  if (!fs.existsSync(file)) return 0;
  const port = Number(fs.readFileSync(file, "utf8").split("\n")[0]);
  return Number.isInteger(port) && port > 0 ? port : 0;
}

function chromeDetail(chrome, stderr) {
  return [chrome.spawnFailure, Buffer.concat(stderr).toString().trim()].filter(Boolean).join("\n");
}

// Chrome writes the port it actually bound into DevToolsActivePort. Asking for a
// free port first, then fetching 127.0.0.1, misses the debugger when Chrome
// binds that port on IPv6 only or finishes binding after the probe is closed.
function waitForDebugger(dir, chrome) {
  const stderr = [];
  chrome.stderr.on("data", (chunk) => {
    stderr.push(chunk);
    if (stderr.length > 40) stderr.shift();
  });
  return new Promise((resolve, reject) => {
    const started = Date.now();
    function fail() {
      const detail = chromeDetail(chrome, stderr);
      reject(new Error("Chrome did not open a debugger" + (detail ? `\n${detail}` : "")));
    }
    function attempt() {
      if (chrome.spawnFailure || chrome.exitCode != null) {
        fail();
        return;
      }
      const port = debuggingPort(dir);
      if (!port) {
        if (Date.now() - started > 20000) fail();
        else setTimeout(attempt, 20);
        return;
      }
      fetch(`http://127.0.0.1:${port}/json`).then((res) => res.json()).then(resolve).catch(() => {
        if (Date.now() - started > 20000) fail();
        else setTimeout(attempt, 20);
      });
    }
    attempt();
  });
}

function connect(url) {
  const ws = new WebSocket(url);
  let id = 0;
  const pending = new Map();
  const methods = new Map();
  ws.addEventListener("message", (ev) => {
    const msg = JSON.parse(ev.data);
    if (msg.id && pending.has(msg.id)) {
      pending.get(msg.id)(msg);
      pending.delete(msg.id);
    }
    if (msg.method && methods.has(msg.method)) {
      methods.get(msg.method)(msg);
    }
  });
  const opened = new Promise((resolve) => ws.addEventListener("open", resolve));
  function send(method, params = {}) {
    const msgId = ++id;
    return new Promise((resolve) => {
      pending.set(msgId, resolve);
      ws.send(JSON.stringify({ id: msgId, method, params }));
    });
  }
  function until(method) {
    return new Promise((resolve) => methods.set(method, resolve));
  }
  return opened.then(() => ({ ws, send, until }));
}

async function evaluate(send, expression) {
  const res = await send("Runtime.evaluate", { expression, returnByValue: true });
  return res.result && res.result.result && res.result.result.value;
}

async function press(send, key) {
  const enter = key === "Enter";
  const base = enter
    ? { key: "Enter", code: "Enter", windowsVirtualKeyCode: 13, nativeVirtualKeyCode: 13 }
    : { key: " ", code: "Space", windowsVirtualKeyCode: 32, nativeVirtualKeyCode: 32, text: " " };
  if (enter) {
    await send("Input.dispatchKeyEvent", { type: "rawKeyDown", ...base });
    await send("Input.dispatchKeyEvent", { type: "char", ...base, text: "\r" });
  } else {
    await send("Input.dispatchKeyEvent", { type: "keyDown", ...base });
  }
  await send("Input.dispatchKeyEvent", { type: "keyUp", ...base });
}

async function toggleState(send, selector) {
  return evaluate(send, `(() => {
    const marker = document.querySelector(${JSON.stringify(selector)});
    const details = marker && marker.closest("details");
    return {
      found: Boolean(marker),
      tag: marker && marker.tagName,
      open: Boolean(details && details.open),
      expanded: marker && marker.getAttribute("aria-expanded"),
    };
  })()`);
}

async function focusAndPress(send, selector, key) {
  await evaluate(send, `document.querySelector(${JSON.stringify(selector)}).focus()`);
  await press(send, key);
  return toggleState(send, selector);
}

test("chrome lookup does not invent a binary", () => {
  const candidates = ["no-such-chrome-agnesse", "/no/such/Google Chrome"];
  assert.equal(findChrome(candidates), "");
  assert.match(missingChromeMessage(candidates), /No Chrome binary found/);
  assert.match(missingChromeMessage(candidates), /no-such-chrome-agnesse/);
});

test("a child that failed to spawn is not awaited", async () => {
  const child = new EventEmitter();
  child.exitCode = -2;
  child.signalCode = null;
  child.kill = () => {};
  const started = Date.now();
  await stopChild(child, 5000);
  assert.ok(Date.now() - started < 200);
});

test("the debugger port is the first line Chrome writes", () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "agnesse-devtools-"));
  try {
    assert.equal(debuggingPort(dir), 0);
    fs.mkdirSync(path.join(dir, "profile"));
    assert.equal(debuggingPort(dir), 0);
    fs.writeFileSync(path.join(dir, "profile", "DevToolsActivePort"), "9222\n/devtools/browser/abc\n");
    assert.equal(debuggingPort(dir), 9222);
    fs.writeFileSync(path.join(dir, "profile", "DevToolsActivePort"), "nope\n");
    assert.equal(debuggingPort(dir), 0);
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
});

async function withChrome(t, html, check) {
  const chromePath = findChrome();
  if (!chromePath) {
    t.skip(missingChromeMessage());
    return;
  }
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "agnesse-disclosure-"));
  fs.writeFileSync(path.join(dir, "index.html"), html);
  fs.copyFileSync(scriptPath, path.join(dir, "agnesse.js"));
  fs.copyFileSync(cssPath, path.join(dir, "agnesse.css"));
  const web = await startServer(dir);
  fs.mkdirSync(path.join(dir, "profile"));
  let socket;
  const chrome = spawn(chromePath, [
    "--headless=new",
    "--remote-debugging-port=0",
    "--remote-debugging-address=127.0.0.1",
    "--no-sandbox",
    "--disable-gpu",
    "--disable-dev-shm-usage",
    "--no-first-run",
    `--user-data-dir=${path.join(dir, "profile")}`,
    "about:blank",
  ], { stdio: ["ignore", "ignore", "pipe"] });
  chrome.on("error", (error) => {
    chrome.spawnFailure = error.message;
  });
  try {
    const targets = await waitForDebugger(dir, chrome);
    const page = targets.find((item) => item.type === "page");
    const connected = await connect(page.webSocketDebuggerUrl);
    socket = connected.ws;
    const { send, until } = connected;
    await send("Page.enable");
    const loaded = until("Page.loadEventFired");
    await send("Page.navigate", { url: `http://127.0.0.1:${web.port}/` });
    await loaded;
    await check(send);
    socket.close();
  } finally {
    if (socket) socket.close();
    await stopChild(chrome);
    chrome.stderr.destroy();
    chrome.unref();
    web.server.closeAllConnections();
    web.server.close();
    try {
      fs.rmSync(dir, { recursive: true, force: true });
    } catch (error) {
      // The profile can still be flushing after Chrome exits. The checks already ran.
    }
  }
}

function sectionExpression(name) {
  return `[...document.querySelectorAll("#test-results details.agnesse-section")].find((item) => {
    const link = item.querySelector("summary a");
    return link && link.textContent === ${JSON.stringify(name)};
  })`;
}

async function sectionView(send, name) {
  return evaluate(send, `(() => {
    const details = ${sectionExpression(name)};
    const marker = details && details.querySelector("summary .disclosure");
    return {
      open: Boolean(details && details.open),
      expanded: marker && marker.getAttribute("aria-expanded"),
      text: details ? details.innerText : "",
    };
  })()`);
}

async function hoverSymbol(send, index) {
  const found = await evaluate(send, `(() => {
    const span = document.querySelectorAll("#test-results span.symbol")[${index}];
    if (!span) return false;
    span.dispatchEvent(new MouseEvent("mouseover", { bubbles: true }));
    return true;
  })()`);
  assert.equal(found, true, "symbol is on the page");
  return symbolTip(send, index);
}

async function focusSymbol(send) {
  await evaluate(send, "document.querySelector('#test-results span.symbol').focus()");
  return symbolTip(send, 0);
}

async function symbolTip(send, index) {
  return evaluate(send, `(() => {
    const span = document.querySelectorAll("#test-results span.symbol")[${index}];
    const tip = document.getElementById("symbol-tip");
    const style = tip && getComputedStyle(tip);
    const rect = tip && tip.getBoundingClientRect();
    const table = span && span.closest("table");
    return {
      text: span && span.textContent,
      value: span && span.getAttribute("data-value"),
      shown: Boolean(tip && tip.classList.contains("shown")),
      display: style && style.display,
      position: style && style.position,
      whiteSpace: style && style.whiteSpace,
      wrap: style && style.overflowWrap,
      parent: tip && tip.parentNode && tip.parentNode.tagName,
      inTable: Boolean(tip && table && table.contains(tip)),
      width: rect ? rect.width : 0,
      top: rect ? rect.top : -1,
    };
  })()`);
}

async function clickBox(send, box) {
  await send("Input.dispatchMouseEvent", {
    type: "mousePressed", x: box.x, y: box.y, button: "left", clickCount: 1,
  });
  await send("Input.dispatchMouseEvent", {
    type: "mouseReleased", x: box.x, y: box.y, button: "left", clickCount: 1,
  });
}

async function clickDisclosure(send, name) {
  const box = await evaluate(send, `(() => {
    const details = ${sectionExpression(name)};
    const el = details && details.querySelector("summary .disclosure");
    if (!el) return null;
    el.scrollIntoView({ block: "center" });
    const rect = el.getBoundingClientRect();
    return { x: rect.x + rect.width / 2, y: rect.y + rect.height / 2 };
  })()`);
  assert.ok(box, name + " disclosure is on the page");
  await clickBox(send, box);
}

async function clickScenario(send, inside) {
  const box = await evaluate(send, `(() => {
    const calls = [...document.querySelectorAll("#test-results details.scenario-call")].filter((call) => {
      const nested = Boolean(call.closest("details.agnesse-section"));
      return nested === ${inside ? "true" : "false"};
    });
    const el = calls[0] && calls[0].querySelector(".scenario-toggle");
    if (!el) return null;
    el.scrollIntoView({ block: "center" });
    const rect = el.getBoundingClientRect();
    return {
      x: rect.x + rect.width / 2,
      y: rect.y + rect.height / 2,
      open: Boolean(calls[0].open),
      expanded: el.getAttribute("aria-expanded"),
    };
  })()`);
  assert.ok(box, "scenario toggle is on the page");
  await clickBox(send, box);
  return box;
}

test("enter and space on the disclosure toggle a section in Chrome", async (t) => {
  await withChrome(t, pageHtml(), async (send) => {
    const opened = await focusAndPress(send, "#static .disclosure", "Enter");
    assert.equal(opened.open, true, "Enter expands a focused disclosure");
    assert.equal(opened.expanded, "true");
    const closed = await focusAndPress(send, "#static .disclosure", " ");
    assert.equal(closed.open, false, "Space collapses a focused disclosure");
    assert.equal(closed.expanded, "false");

    const rendered = await focusAndPress(send, "#test-results .disclosure", "Enter");
    assert.equal(rendered.tag, "BUTTON");
    assert.equal(rendered.open, true, "Enter expands a result section");
    const renderedClosed = await focusAndPress(send, "#test-results .disclosure", " ");
    assert.equal(renderedClosed.open, false);
    assert.equal(renderedClosed.expanded, "false");

    const symbols = await evaluate(send, `(() => {
      const cells = Array.from(document.querySelectorAll("#test-results table.script td"));
      return cells.map((td) => ({
        text: td.textContent,
        marks: Array.from(td.querySelectorAll("span.symbol")).map((span) => ({
          text: span.textContent,
          value: span.getAttribute("data-value"),
          title: span.getAttribute("title"),
          tab: span.getAttribute("tabindex"),
          cursor: getComputedStyle(span).cursor,
          border: getComputedStyle(span).borderBottomStyle,
        })),
      }));
    })()`);
    assert.equal(symbols.length, 3);
    assert.equal(symbols[0].text, "$C1=");
    assert.equal(symbols[0].marks[0].value, "{\"status\":\"rejected\",\"reason\":\"a < b\"}");
    assert.equal(symbols[0].marks[0].title, null);
    assert.equal(symbols[0].text.includes("rejected"), false);
    assert.equal(symbols[1].text, "prefix $A and $B");
    assert.equal(symbols[1].marks[0].value, "1");
    assert.equal(symbols[1].marks[1].value, "[x]");
    assert.equal(symbols[1].text.includes("[x]"), false);
    assert.equal(symbols[2].text, "$SECRET_token");
    assert.equal(symbols[2].marks[0].value, "*****");
    assert.equal(symbols[2].text.includes("hidden"), false);
    symbols.forEach((cell) => {
      cell.marks.forEach((mark) => {
        assert.equal(mark.cursor, "help");
        assert.equal(mark.border, "dotted");
        assert.equal(mark.title, null);
        assert.equal(mark.tab, "0");
      });
    });

    const hovered = await hoverSymbol(send, 0);
    assert.equal(hovered.text, "$C1=");
    assert.equal(hovered.shown, true);
    assert.equal(hovered.display, "block");
    assert.equal(hovered.position, "fixed");
    assert.equal(hovered.whiteSpace, "pre-wrap");
    assert.equal(hovered.parent, "BODY");
    assert.equal(hovered.inTable, false);
    assert.ok(hovered.width > 0);
    assert.ok(hovered.top >= 0);
    const focused = await focusSymbol(send);
    assert.equal(focused.shown, true);
    assert.equal(focused.value, hovered.value);
  });
});

test("clicking > on a finished result page toggles included sections in Chrome", async (t) => {
  await withChrome(t, streamedPageHtml(), async (send) => {
    const shown = {
      SetUp: "do thing",
      TearDown: "torn down",
      ScenarioLibrary: "library step",
      Included: "included page",
    };
    for (const name of Object.keys(shown)) {
      const closed = await sectionView(send, name);
      assert.equal(closed.open, false, name + " starts collapsed");
      assert.equal(closed.text.includes(shown[name]), false, name + " hides its results");
      await clickDisclosure(send, name);
      const open = await sectionView(send, name);
      assert.equal(open.open, true, "clicking > opens " + name);
      assert.equal(open.expanded, "true");
      assert.equal(open.text.includes(shown[name]), true, name + " shows its results");
      await clickDisclosure(send, name);
      const again = await sectionView(send, name);
      assert.equal(again.open, false, "clicking > again closes " + name);
      assert.equal(again.expanded, "false");
      assert.equal(again.text.includes(shown[name]), false);
    }

    await clickDisclosure(send, "SetUp");
    const nestedBefore = await clickScenario(send, true);
    assert.equal(nestedBefore.open, false, "a scenario inside SetUp starts collapsed");
    const nested = await evaluate(send, `(() => {
      const call = document.querySelector("#test-results details.agnesse-section details.scenario-call");
      return {
        open: Boolean(call && call.open),
        expanded: call && call.querySelector(".scenario-toggle").getAttribute("aria-expanded"),
        sectionOpen: Boolean(call && call.closest("details.agnesse-section").open),
      };
    })()`);
    assert.equal(nested.open, true, "clicking the scenario icon expands it");
    assert.equal(nested.expanded, "true");
    assert.equal(nested.sectionOpen, true);
    assert.equal((await sectionView(send, "SetUp")).text.includes("ok"), true);

    const pageBefore = await clickScenario(send, false);
    assert.equal(pageBefore.open, false);
    const pageCall = await evaluate(send, `(() => {
      const call = [...document.querySelectorAll("#test-results details.scenario-call")].find((item) => {
        return !item.closest("details.agnesse-section");
      });
      return {
        open: Boolean(call && call.open),
        expanded: call && call.querySelector(".scenario-toggle").getAttribute("aria-expanded"),
        text: call ? call.innerText : "",
      };
    })()`);
    assert.equal(pageCall.open, true);
    assert.equal(pageCall.expanded, "true");
    assert.equal(pageCall.text.includes("[no] expected [yes]"), true);
  });
});
