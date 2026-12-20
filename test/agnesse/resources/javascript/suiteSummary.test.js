const assert = require("node:assert/strict");
const fs = require("fs");
const path = require("path");
const test = require("node:test");
const vm = require("vm");

// Mutation workers overlay the source through the working directory.
const root = process.cwd();
const sourcePath = path.join(root, "src/agnesse/resources/javascript/agnesse.js");
const cssPath = path.join(root, "src/agnesse/resources/css/agnesse.css");

function walk(node) {
  const found = [];
  (node.children || []).forEach((child) => {
    found.push(child);
    walk(child).forEach((item) => found.push(item));
  });
  return found;
}

function matches(el, selector) {
  if (selector.charAt(0) === "#") {
    return el.id === selector.slice(1);
  }
  const dot = selector.indexOf(".");
  const tag = (dot < 0 ? selector : selector.slice(0, dot)).toUpperCase();
  const className = dot < 0 ? "" : selector.slice(dot + 1);
  if (tag && el.tagName !== tag) {
    return false;
  }
  if (className && !el.className.split(/\s+/).includes(className)) {
    return false;
  }
  return true;
}

function queryAll(start, selector) {
  const found = [];
  selector.split(",").forEach((group) => {
    let nodes = [start];
    group.trim().split(/\s+/).filter(Boolean).forEach((part) => {
      const next = [];
      nodes.forEach((node) => {
        walk(node).forEach((el) => {
          if (matches(el, part)) {
            next.push(el);
          }
        });
      });
      nodes = next;
    });
    nodes.forEach((node) => {
      if (!found.includes(node)) {
        found.push(node);
      }
    });
  });
  return found;
}

function createElement(tag) {
  const el = {
    tagName: String(tag).toUpperCase(),
    className: "",
    textContent: "",
    id: "",
    href: "",
    checked: false,
    style: {},
    children: [],
    parentNode: null,
    _listeners: {},
  };
  el.classList = {
    contains(name) {
      return el.className.split(/\s+/).includes(name);
    },
    add(name) {
      if (!el.classList.contains(name)) {
        el.className = `${el.className} ${name}`.trim();
      }
    },
    remove(name) {
      el.className = el.className.split(/\s+/).filter((part) => part && part !== name).join(" ");
    },
    toggle(name, force) {
      const on = force === undefined ? !el.classList.contains(name) : Boolean(force);
      if (on) {
        el.classList.add(name);
      } else {
        el.classList.remove(name);
      }
      return on;
    },
  };
  el.setAttribute = (name, value) => {
    el.attributes = el.attributes || {};
    el.attributes[name] = value;
  };
  el.getAttribute = (name) => (el.attributes || {})[name];
  el.appendChild = (child) => {
    child.parentNode = el;
    el.children.push(child);
    return child;
  };
  el.remove = () => {
    const parent = el.parentNode;
    if (!parent) {
      return;
    }
    const at = parent.children.indexOf(el);
    if (at >= 0) {
      parent.children.splice(at, 1);
    }
    el.parentNode = null;
  };
  el.insertBefore = (child, ref) => {
    child.parentNode = el;
    const at = el.children.indexOf(ref);
    if (at < 0) {
      el.children.push(child);
    } else {
      el.children.splice(at, 0, child);
    }
    return child;
  };
  el.addEventListener = (type, fn) => {
    el._listeners[type] = el._listeners[type] || [];
    el._listeners[type].push(fn);
  };
  el.dispatchEvent = (eventOrType) => {
    const event = typeof eventOrType === "string"
      ? { type: eventOrType, preventDefault() {}, stopPropagation() {} }
      : eventOrType;
    (el._listeners[event.type] || []).forEach((fn) => fn.call(el, event));
  };
  el.querySelector = (selector) => queryAll(el, selector)[0] || null;
  el.querySelectorAll = (selector) => queryAll(el, selector);
  el.closest = (selector) => {
    let node = el;
    while (node) {
      if (node.tagName && matches(node, selector)) {
        return node;
      }
      node = node.parentNode;
    }
    return null;
  };
  el.scrollIntoView = (options) => {
    el.scrolled = options;
  };
  el.contains = (node) => {
    let current = node;
    while (current) {
      if (current === el) return true;
      current = current.parentNode;
    }
    return false;
  };
  el.getBoundingClientRect = () => el.box || {
    left: 0, top: 0, right: 8, bottom: 8, width: 8, height: 8,
  };
  return el;
}

function page() {
  const document = createElement("document");
  const body = createElement("body");
  document.body = body;
  document.children = [body];
  document.appendChild = body.appendChild;
  const summaries = createElement("div");
  summaries.id = "test-summaries";
  const summary = createElement("div");
  summary.id = "test-summary";
  const results = createElement("div");
  results.id = "test-results";
  const hide = createElement("input");
  hide.id = "hidePassedTests";
  body.appendChild(summaries);
  body.appendChild(summary);
  body.appendChild(results);
  body.appendChild(hide);
  document.createElement = createElement;
  document.createTextNode = (text) => {
    const node = createElement("#text");
    node.textContent = text;
    return node;
  };
  document.getElementById = (id) => walk(document).find((el) => el.id === id) || null;
  document.querySelectorAll = (selector) => queryAll(document, selector);
  document.addEventListener = body.addEventListener;
  document.dispatchEvent = body.dispatchEvent;
  return { document, summaries, summary, results, hide };
}

function render(events, prepare, streamed) {
  const view = page();
  const context = { document: view.document, console };
  context.window = context;
  vm.createContext(context);
  vm.runInContext(fs.readFileSync(sourcePath, "utf8"), context, { filename: sourcePath });
  if (prepare) {
    prepare(view);
  }
  if (streamed) {
    events.forEach((event) => context.AgNesseResults.apply(event));
  }
  view.document.dispatchEvent("DOMContentLoaded");
  if (!streamed) {
    events.forEach((event) => context.AgNesseResults.apply(event));
  }
  context.innerWidth = 800;
  context.innerHeight = 600;
  view.window = context;
  view.apply = (event) => context.AgNesseResults.apply(event);
  view.resultsApi = context.AgNesseResults;
  view.onbeforeunload = context.onbeforeunload;
  return view;
}

function resultRow(cells) {
  const row = createElement("tr");
  cells.forEach(([className, text]) => {
    const cell = createElement("td");
    cell.className = className;
    if (text != null) {
      cell.textContent = text;
    }
    row.appendChild(cell);
  });
  return row;
}

function appendResultRows(parent) {
  return [
    [["pass", "ok"]],
    [["pass", "kept"], ["error", "boom"]],
    [["fail", "bad"]],
    [["fail", "bad"], ["pass", "kept"]],
    [["", "note"]],
    [["error", "boom"]],
  ].map((cells) => parent.appendChild(resultRow(cells)));
}

function assertResultRows(rows, passHidden) {
  assert.equal(classes(rows[0]).includes("hidden"), passHidden);
  rows.slice(1).forEach((row) => {
    assert.ok(!classes(row).includes("hidden"));
  });
}

function texts(nodes) {
  return nodes.map((node) => node.textContent);
}

function classes(el) {
  return el.className.split(/\s+/).filter(Boolean);
}

function countCells(row) {
  return row.children.filter((cell) => classes(cell).includes("count"));
}

const SUITE = "AgNesse.SuiteAcceptanceTests";
const EDIT = `${SUITE}.SuiteEditResponderTests.TestEditNewPage`;

test("summary rows put counts before a name relative to the suite", () => {
  const view = render([
    { event: "run-started", pages: 2, root: SUITE },
    {
      event: "page-done",
      path: EDIT,
      status: "pass",
      counts: { right: 5, wrong: 0, ignored: 2, exceptions: 1 },
      index: 1,
      pages: 2,
    },
    {
      event: "page-done",
      path: "XrefOne",
      status: "fail",
      counts: { right: 0, wrong: 3, ignored: 0, exceptions: 0 },
      index: 2,
      pages: 2,
    },
  ]);

  const css = fs.readFileSync(cssPath, "utf8");
  assert.match(css, /#test-summaries \.suite-summary \.count \{[^}]*text-align:\s*right/);

  const table = view.summaries.querySelector("table.suite-summary");
  assert.ok(table, "summary list is a table");
  const headers = table.querySelector("thead").querySelector("tr").children;
  assert.equal(table.querySelector("thead").children.length, 1);
  assert.deepEqual(texts(headers), ["right", "wrong", "ignored", "exceptions", "test"]);
  assert.deepEqual(headers.map((cell) => cell.className), ["count", "count", "count", "count", ""]);

  const rows = table.querySelector("tbody").children;
  assert.equal(rows.length, 2);

  assert.deepEqual(texts(countCells(rows[0])), ["5", "0", "2", "1"]);
  assert.deepEqual(rows[0].children.map((cell) => cell.className), ["count", "count", "count", "count", ""]);
  assert.ok(classes(rows[0]).includes("pass"));
  const link = rows[0].querySelector("a");
  assert.equal(link.textContent, "SuiteEditResponderTests.TestEditNewPage");
  assert.equal(link.href, `/${EDIT}`);

  assert.deepEqual(texts(countCells(rows[1])), ["0", "3", "0", "0"]);
  assert.ok(classes(rows[1]).includes("fail"));
  assert.equal(rows[1].querySelector("a").textContent, "XrefOne");
  assert.equal(rows[1].querySelector("a").href, "/XrefOne");
  assert.equal(view.summary.textContent, "5 right, 3 wrong, 1 exceptions");
  assert.equal(view.document.getElementById("progressBar").textContent, "Running tests ... (2/2)");
});

test("a page outside the suite keeps its path, and the suite page names itself", () => {
  const view = render([
    { event: "run-started", pages: 3, root: SUITE },
    {
      event: "page-done",
      path: SUITE,
      status: "pass",
      counts: { right: 1, wrong: 0, ignored: 0, exceptions: 0 },
      index: 1,
      pages: 3,
    },
    {
      event: "page-done",
      path: "AgNesse.SuiteAcceptanceTestsExtra.Child",
      status: "fail",
      counts: { right: 0, wrong: 1, ignored: 0, exceptions: 0 },
      index: 2,
      pages: 3,
    },
    { event: "page-done", path: `${SUITE}.NoCounts`, status: "empty", index: 3, pages: 3 },
  ]);
  const rows = view.summaries.querySelector("tbody").children;
  assert.equal(rows[0].querySelector("a").textContent, "(SuiteAcceptanceTests)");
  assert.equal(rows[0].querySelector("a").href, `/${SUITE}`);
  assert.equal(rows[1].querySelector("a").textContent, "AgNesse.SuiteAcceptanceTestsExtra.Child");
  assert.deepEqual(texts(countCells(rows[2])), ["0", "0", "0", "0"]);
  assert.equal(rows[2].querySelector("a").textContent, "NoCounts");
  assert.equal(rows[2].querySelector("a").href, `/${SUITE}.NoCounts`);

  const unnamed = render([
    { event: "run-started", pages: 1 },
    {
      event: "page-done",
      path: `${SUITE}.Test`,
      status: "pass",
      counts: { right: 1, wrong: 0, ignored: 0, exceptions: 0 },
      index: 1,
      pages: 1,
    },
    { event: "page-done", status: "error", counts: { right: 0, wrong: 0, ignored: 0, exceptions: 4 } },
    { event: "page-done", path: "Bare" },
  ]);
  const loose = unnamed.summaries.querySelector("tbody").children;
  assert.equal(loose[0].querySelector("a").textContent, `${SUITE}.Test`);
  assert.equal(loose[1].querySelector("a").textContent, "");
  assert.equal(loose[1].querySelector("a").href, "");
  assert.deepEqual(texts(countCells(loose[1])), ["0", "0", "0", "4"]);
  assert.ok(classes(loose[1]).includes("error"));
  assert.equal(loose[2].querySelector("a").textContent, "Bare");
  assert.equal(loose[2].className, "");
  assert.deepEqual(texts(countCells(loose[2])), ["0", "0", "0", "0"]);
});

test("hide passed still hides passed result rows and hides passed summary rows", () => {
  const view = render([
    { event: "run-started", pages: 2, root: "SuitePage" },
    {
      event: "page-done",
      path: "SuitePage.Passing",
      status: "pass",
      counts: { right: 1, wrong: 0, ignored: 0, exceptions: 0 },
      index: 1,
      pages: 2,
    },
    {
      event: "page-done",
      path: "SuitePage.Failing",
      status: "fail",
      counts: { right: 0, wrong: 1, ignored: 0, exceptions: 0 },
      index: 2,
      pages: 2,
    },
  ]);
  const rows = appendResultRows(view.results);
  const summaryRows = () => view.summaries.querySelector("tbody").children;

  assert.ok(!rows.some((row) => classes(row).includes("hidden")));
  assert.ok(![...summaryRows()].some((row) => classes(row).includes("hidden")));

  view.hide.checked = true;
  view.hide.dispatchEvent("change");
  assertResultRows(rows, true);
  assert.ok(classes(summaryRows()[0]).includes("hidden"));
  assert.ok(!classes(summaryRows()[1]).includes("hidden"));

  view.apply({
    event: "page-done",
    path: "SuitePage.Later",
    status: "pass",
    counts: { right: 2, wrong: 0, ignored: 0, exceptions: 0 },
    index: 3,
    pages: 4,
  });
  view.apply({
    event: "page-done",
    path: "SuitePage.LaterFail",
    status: "fail",
    counts: { right: 0, wrong: 3, ignored: 0, exceptions: 0 },
    index: 4,
    pages: 4,
  });
  assert.equal(summaryRows().length, 4);
  assert.ok(classes(summaryRows()[2]).includes("hidden"));
  assert.ok(!classes(summaryRows()[3]).includes("hidden"));
  assert.equal(summaryRows()[2].querySelector("a").textContent, "Later");
  assert.equal(summaryRows()[3].querySelector("a").textContent, "LaterFail");

  view.hide.checked = false;
  view.hide.dispatchEvent("change");
  assert.ok(!rows.some((row) => classes(row).includes("hidden")));
  assert.ok(![...summaryRows()].some((row) => classes(row).includes("hidden")));
});

test("hide passed hides pass and killed pages and keeps fail survived error and empty", () => {
  const pages = [
    ["SuitePage.Passing", "pass", { right: 1, wrong: 0, ignored: 0, exceptions: 0 }],
    ["SuitePage.Killed", "killed", { right: 0, wrong: 1, ignored: 0, exceptions: 0 }],
    ["SuitePage.Failing", "fail", { right: 0, wrong: 1, ignored: 0, exceptions: 0 }],
    ["SuitePage.Survived", "survived", { right: 1, wrong: 0, ignored: 0, exceptions: 0 }],
    ["SuitePage.Boom", "error", { right: 0, wrong: 0, ignored: 0, exceptions: 1 }],
    ["SuitePage.Blank", "empty", { right: 0, wrong: 0, ignored: 0, exceptions: 0 }],
  ];
  const events = [{ event: "run-started", pages: pages.length, root: "SuitePage" }];
  pages.forEach(([path, status, counts], index) => {
    events.push({ event: "page-started", path });
    events.push({
      event: "table-done",
      path,
      block: { name: "script", rows: [{ cells: [{ status: status === "pass" || status === "survived" ? "pass" : "fail", expected: "ok", actual: "ok" }] }] },
    });
    events.push({
      event: "page-done",
      path,
      status,
      counts,
      index: index + 1,
      pages: pages.length,
    });
  });
  const view = render(events);
  const summaryRows = () => [...view.summaries.querySelector("tbody").children];
  const sections = () => [...view.results.querySelectorAll("section.page-result")];

  view.hide.checked = true;
  view.hide.dispatchEvent("change");

  const hidden = new Set(["pass", "killed"]);
  summaryRows().forEach((row, index) => {
    assert.equal(classes(row).includes("hidden"), hidden.has(pages[index][1]), pages[index][1]);
  });
  sections().forEach((section, index) => {
    assert.equal(classes(section).includes("hidden"), hidden.has(pages[index][1]), pages[index][1]);
  });

  view.hide.checked = false;
  view.hide.dispatchEvent("change");
  summaryRows().forEach((row) => assert.ok(!classes(row).includes("hidden")));
  sections().forEach((section) => assert.ok(!classes(section).includes("hidden")));
});

test("the progress line shows no pages done when the run starts", () => {
  const view = render([]);
  view.apply({ event: "run-started", pages: 4, root: SUITE });
  assert.equal(view.document.getElementById("progressBar").textContent, "Running tests ... (0/4)");
});

test("a table that never ran stays out of the exceptions column", () => {
  const view = render([
    { event: "run-started", pages: 2, root: SUITE },
    {
      event: "page-done",
      path: `${SUITE}.Boom`,
      status: "error",
      counts: { right: 0, wrong: 0, ignored: 0, exceptions: 0, tableFailures: 2 },
      index: 1,
      pages: 2,
    },
    {
      event: "page-done",
      path: `${SUITE}.Skipped`,
      status: "ignore",
      counts: { right: 0, wrong: 0, ignored: 3, exceptions: 0 },
      index: 2,
      pages: 2,
    },
  ]);
  const rows = view.summaries.querySelector("tbody").children;
  assert.ok(classes(rows[0]).includes("error"));
  assert.deepEqual(texts(countCells(rows[0])), ["0", "0", "0", "0"]);
  assert.equal(rows[0].querySelector("a").textContent, "Boom");
  assert.ok(classes(rows[1]).includes("ignore"));
  assert.equal(texts(countCells(rows[1]))[2], "3");
  assert.equal(rows[1].querySelector("a").textContent, "Skipped");
});

test("a run with no summary list still finishes the page", () => {
  const view = render([
    {
      event: "page-done",
      path: EDIT,
      status: "pass",
      counts: { right: 1, wrong: 0, ignored: 0, exceptions: 0 },
      index: 1,
      pages: 1,
    },
  ], (next) => {
    next.summaries.remove();
  });
  assert.equal(view.document.getElementById("test-summaries"), null);
  assert.equal(view.document.querySelectorAll("table.suite-summary").length, 0);
  assert.match(view.summary.textContent, /1 right/);
});

test("a summary row stays visible when the hide control is absent", () => {
  const view = render([
    { event: "run-started", pages: 1, root: SUITE },
    {
      event: "page-done",
      path: EDIT,
      status: "pass",
      counts: { right: 1, wrong: 0, ignored: 0, exceptions: 0 },
      index: 1,
      pages: 1,
    },
  ], (next) => {
    next.hide.remove();
  });
  const row = view.summaries.querySelector("tbody").children[0];
  assert.ok(!classes(row).includes("hidden"));
  assert.equal(view.document.getElementById("hidePassedTests"), null);
});

test("hide passed still hides result rows when the page has no summary table", () => {
  const view = render([]);
  view.summaries.remove();
  const rows = appendResultRows(view.results);
  view.hide.checked = true;
  view.hide.dispatchEvent("change");
  assertResultRows(rows, true);
  assert.equal(view.document.querySelectorAll("table.suite-summary").length, 0);
});

test("the page heading in the output stays the full path", () => {
  const view = render([{ event: "page-started", path: EDIT }]);
  assert.equal(view.results.querySelector("h2").textContent, EDIT);
});

function passedBlock(name) {
  return {
    name,
    status: "pass",
    rows: [{ cells: [{ status: "pass", expected: "agnesse.fixtures" }] }],
  };
}

// Chrome turns Enter and Space on a button into a click unless the keydown is canceled.
function pressKey(el, key) {
  let canceled = false;
  el.dispatchEvent({
    type: "keydown",
    key,
    preventDefault() { canceled = true; },
    stopPropagation() {},
  });
  if (!canceled && el.tagName === "BUTTON" && (key === "Enter" || key === " ")) {
    el.dispatchEvent({ type: "click", preventDefault() {}, stopPropagation() {} });
  }
}

test("enter and space on a focused disclosure toggle the section", () => {
  const view = render([
    { event: "page-started", path: "Suite.Child" },
    {
      event: "table-done",
      path: "Suite.Child",
      origin: "SetUp",
      originPath: "Suite.SetUp",
      block: passedBlock("import"),
    },
  ]);
  const details = view.results.querySelector("details");
  const marker = details.querySelector(".disclosure");
  assert.equal(details.open || false, false);

  pressKey(marker, "Enter");
  assert.equal(details.open, true);
  assert.equal(marker.attributes["aria-expanded"], "true");

  pressKey(marker, " ");
  assert.equal(details.open, false);
  assert.equal(marker.attributes["aria-expanded"], "false");

  pressKey(marker, "a");
  assert.equal(details.open, false);
});

function clickControl(el) {
  el.dispatchEvent({ type: "click", preventDefault() {}, stopPropagation() {} });
}

function sectionNamed(view, name) {
  return view.results.querySelectorAll("details.agnesse-section").find((details) => {
    const link = details.querySelector("a");
    return link && link.textContent === name;
  });
}

function assertDisclosureToggles(details, name) {
  const marker = details.querySelector("button.disclosure");
  assert.equal(details.open || false, false, name + " starts collapsed");
  clickControl(marker);
  assert.equal(details.open, true, "clicking > opens " + name);
  assert.equal(marker.getAttribute("aria-expanded"), "true");
  clickControl(marker);
  assert.equal(details.open, false, "clicking > again closes " + name);
  assert.equal(marker.getAttribute("aria-expanded"), "false");
}

test("clicking > on a finished result page opens and closes included sections", () => {
  const view = render([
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
      block: passedBlock("script"),
    },
    {
      event: "table-done",
      path: "Suite.Child",
      origin: "ScenarioLibrary",
      originPath: "Suite.ScenarioLibrary",
      block: passedBlock("scenario"),
    },
    {
      event: "table-done",
      path: "Suite.Child",
      origin: "Included",
      originPath: "Suite.Included",
      block: passedBlock("script"),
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
  ], null, true);

  ["SetUp", "TearDown", "ScenarioLibrary", "Included"].forEach((name) => {
    assertDisclosureToggles(sectionNamed(view, name), name);
  });

  const setup = sectionNamed(view, "SetUp");
  clickControl(setup.querySelector("button.disclosure"));
  const nested = setup.querySelector("details.scenario-call");
  assert.equal(nested.open || false, false);
  view.document.dispatchEvent({
    type: "click",
    target: nested.querySelector(".scenario-toggle"),
    preventDefault() {},
    stopPropagation() {},
  });
  assert.equal(nested.open, true, "a scenario inside an open section still expands");
  assert.equal(setup.open, true);

  const pageCall = view.results.querySelectorAll("details.scenario-call").find((call) => {
    return call.closest("details.agnesse-section") == null;
  });
  assert.equal(pageCall.open || false, false);
  view.document.dispatchEvent({
    type: "click",
    target: pageCall.querySelector(".scenario-toggle"),
    preventDefault() {},
    stopPropagation() {},
  });
  assert.equal(pageCall.open, true);
  assert.equal(pageCall.querySelector(".scenario-toggle").getAttribute("aria-expanded"), "true");
});

test("enter toggles a disclosure that was already on the page", () => {
  const view = render([], (next) => {
    const details = createElement("details");
    details.className = "agnesse-section";
    const summary = createElement("summary");
    const button = createElement("button");
    button.className = "disclosure";
    button.textContent = ">";
    button.setAttribute("aria-expanded", "false");
    summary.appendChild(button);
    details.appendChild(summary);
    next.document.body.appendChild(details);
  });
  const button = view.document.querySelectorAll("button.disclosure")[0];
  pressKey(button, "Enter");
  assert.equal(button.closest("details").open, true);
  assert.equal(button.attributes["aria-expanded"], "true");
  pressKey(button, " ");
  assert.equal(button.closest("details").open, false);
});

test("an included result section links its name and leaves the marker as the toggle", () => {
  const view = render([
    { event: "page-started", path: "Suite.Child" },
    {
      event: "table-done",
      path: "Suite.Child",
      origin: "SetUp",
      originPath: "Suite.SetUp",
      block: passedBlock("import"),
    },
  ]);
  const details = view.results.querySelector("details.agnesse-section");
  assert.ok(details, "section is a collapsible agnesse-section");
  assert.equal(details.querySelector("button.disclosure").textContent, ">");
  const link = details.querySelector("a");
  assert.equal(link.textContent, "SetUp");
  assert.equal(link.href, "Suite.SetUp");
  assert.equal(link.parentNode.tagName, "SUMMARY");

  const css = fs.readFileSync(cssPath, "utf8");
  assert.match(css, /details\.agnesse-section > summary\s*\{[^}]*pointer-events:\s*none/);
  assert.match(css, /details\.agnesse-section > summary \.disclosure\s*\{[^}]*pointer-events:\s*auto/);
  assert.match(css, /details\.agnesse-section > summary a\s*\{[^}]*pointer-events:\s*auto/);
});

test("a result section with no page keeps a plain title", () => {
  const view = render([
    { event: "page-started", path: "Suite.Child" },
    {
      event: "table-done",
      path: "Suite.Child",
      origin: "Child",
      originPath: "Suite.Child",
      block: passedBlock("import"),
    },
  ]);
  const details = view.results.querySelector("details");
  assert.ok(details);
  const marker = details.querySelector("button.disclosure");
  assert.ok(marker, "the disclosure marker is its own control");
  assert.equal(marker.textContent, ">");
  assert.equal(details.querySelector("a"), null);
  const summary = details.querySelector("summary");
  const title = [summary.textContent].concat((summary.children || []).map((child) => child.textContent)).join("");
  assert.match(title, /import/);
});

test("a page name is kept whole when the run has no suite root", () => {
  const view = render([
    { event: "run-started", pages: 1 },
    {
      event: "page-done",
      path: ".Hidden",
      status: "pass",
      counts: { right: 1, wrong: 0, ignored: 0, exceptions: 0 },
      index: 1,
      pages: 1,
    },
  ]);
  assert.equal(view.summaries.querySelector("a").textContent, ".Hidden");
  assert.equal(view.summaries.querySelector("a").href, "/.Hidden");
});

test("an ignored cell keeps the words that were written", () => {
  const view = render([
    { event: "page-started", path: "Suite.Page" },
    {
      event: "table-done",
      path: "Suite.Page",
      block: {
        name: "script",
        rows: [{ cells: [
          { status: "ignore", actual: "Test not run", expected: "kept" },
          { value: "echo string" },
          { value: "later" },
          { error: { message: "EXECUTE_THROWS" }, value: "5" },
        ] }],
      },
    },
  ]);
  const cells = view.results.querySelectorAll("td");
  assert.equal(cells[0].className, "ignore");
  assert.equal(cells[0].textContent, "kept Test not run");
  assert.equal(cells[1].textContent, "echo string");
  assert.equal(cells[2].textContent, "later");
  assert.equal(cells[3].className, "error");
  assert.equal(cells[3].textContent, "5 EXECUTE_THROWS");
});

test("a failed comparison shows the actual beside the expected", () => {
  const view = render([
    { event: "page-started", path: "Suite.Page" },
    {
      event: "table-done",
      path: "Suite.Page",
      block: {
        name: "script",
        rows: [
          { cells: [
            { value: "ensure", status: "pass" },
            { value: "content contains" },
            { value: "\"wrong\":1" },
          ] },
          { cells: [
            { value: "reject", status: "fail" },
            { value: "<script>" },
          ] },
          { cells: [
            { value: "show", status: "pass" },
            { value: "rendered result" },
          ] },
          { cells: [
            { value: "ensure" },
            { value: "untouched" },
          ] },
          { cells: [
            { status: "fail", actual: "false", expected: "true" },
          ] },
          { cells: [
            { status: "pass", actual: "2 trials", expected: "1" },
          ] },
          { cells: [
            { status: "fail", actual: "1.00", expected: "1.00" },
          ] },
          { cells: [
            { value: "check", status: "pass" },
            { status: "fail", actual: "0", expected: "200" },
          ] },
          { cells: [] },
          { cells: [
            { value: "ensure", status: "fail" },
            { value: "kept", status: "pass" },
          ] },
          { cells: [
            { error: { message: "only" } },
            { actual: "nope", error: { message: "later" } },
          ] },
        ],
      },
    },
  ]);
  const cells = view.results.querySelectorAll("td");
  assert.equal(cells[2].className, "pass");
  assert.equal(cells[2].textContent, "\"wrong\":1");
  assert.equal(cells[4].className, "fail");
  assert.equal(cells[4].textContent, "<script>");
  assert.equal(cells[6].className, "");
  assert.equal(cells[8].className, "");
  assert.equal(cells[9].className, "fail");
  assert.equal(cells[9].innerHTML.includes("[false] expected [true]"), true);
  assert.equal(cells[9].innerHTML.includes("<script>"), false);
  assert.equal(cells[10].className, "pass");
  assert.equal(cells[10].textContent, "2 trials");
  assert.equal(cells[11].textContent, "1.00");
  assert.equal(String(cells[11].textContent).includes("expected"), false);
  assert.equal(cells[13].className, "fail");
  assert.equal(cells[13].innerHTML.includes("[0] expected [200]"), true);
  assert.equal(cells[15].className, "pass");
  assert.equal(cells[15].textContent, "kept");
  assert.equal(cells[16].textContent, "only");
  assert.equal(cells[16].className, "error");
  assert.equal(cells[17].textContent, "nope later");
});

test("a scenario call is collapsed until its icon is pressed", () => {
  const view = render([
    { event: "page-started", path: "Suite.Page" },
    {
      event: "table-done",
      path: "Suite.Page",
      origin: "SetUp",
      block: {
        name: "script",
        rows: [
          { cells: [{ value: "pass" }], scenario: {
            status: "pass",
            blocks: [{ name: "script", status: "pass", rows: [{ cells: [
              { value: "check" },
              { status: "pass", actual: "ok", expected: "ok" },
            ] }] }],
          } },
          { cells: [{ value: "fail" }], scenario: {
            status: "fail",
            blocks: [{ name: "script", status: "fail", rows: [{ cells: [
              { status: "fail", actual: "no", expected: "yes" },
            ] }] }],
          } },
          { cells: [{ value: "note" }], scenario: {
            status: null,
            blocks: [{ name: "script", rows: [{ cells: [{ value: "show" }] }] }],
          } },
          { cells: [{ value: "boom" }], scenario: {
            status: "error",
            blocks: [{ name: "script", status: "error", rows: [{ cells: [
              { status: "error", actual: "bad", expected: "good" },
            ] }] }],
          } },
        ],
      },
    },
  ]);
  const calls = view.results.querySelectorAll("details.scenario-call");
  assert.equal(calls.length, 4);
  assert.equal(calls[0].open, undefined);
  assert.equal(calls[0].className, "scenario-call pass");
  assert.equal(calls[1].className, "scenario-call fail");
  assert.equal(calls[2].className, "scenario-call");
  assert.equal(calls[3].className, "scenario-call error");
  assert.equal(calls[0].querySelector(".when-closed").textContent, "▸");
  assert.equal(calls[0].querySelector(".when-open").textContent, "▾");
  assert.equal(calls[0].querySelector(".scenario-toggle").getAttribute("aria-expanded"), "false");
  assert.equal(calls[1].querySelector("td.fail").innerHTML.includes("[no] expected [yes]"), true);
  assert.equal(view.results.querySelector("details.agnesse-section").open, true);
  const button = calls[0].querySelector(".when-closed");
  view.document.dispatchEvent({
    type: "click",
    target: button,
    preventDefault() {},
    stopPropagation() {},
  });
  assert.equal(calls[0].open, true);
  assert.equal(calls[0].querySelector(".scenario-toggle").getAttribute("aria-expanded"), "true");
  view.document.dispatchEvent({
    type: "click",
    target: button,
    preventDefault() {},
    stopPropagation() {},
  });
  assert.equal(calls[0].open, false);
  view.document.dispatchEvent({ type: "click", target: view.document.body, preventDefault() {}, stopPropagation() {} });
  const loose = createElement("button");
  loose.className = "scenario-toggle";
  view.document.dispatchEvent({ type: "click", target: loose, preventDefault() {}, stopPropagation() {} });
});

test("a rendered result is html and ordinary text stays text", () => {
  const view = render([
    { event: "page-started", path: "Suite.Page" },
    {
      event: "table-done",
      path: "Suite.Page",
      block: {
        name: "script",
        rows: [{ cells: [
          { value: "<div class=\"rendered-test\"><table class=\"agnesse-table\"><tr><td class=\"fail\">1.00</td></tr></table></div>" },
          { value: "1 < 0" },
          { value: "<script>alert(1)</script>" },
        ] }],
      },
    },
  ]);
  const cells = view.results.querySelectorAll("td");
  assert.equal(cells[0].innerHTML.includes("class=\"fail\""), true);
  assert.equal(cells[0].innerHTML.includes(">1.00<"), true);
  assert.equal(cells[0].textContent, "");
  assert.equal(cells[1].textContent, "1 < 0");
  assert.equal(cells[1].innerHTML, undefined);
  assert.equal(cells[2].textContent, "<script>alert(1)</script>");
  assert.equal(cells[2].innerHTML, undefined);
});

test("a symbol cell masks a secret and shows an ordinary value", () => {
  const view = render([
    { event: "page-started", path: "Suite.Child" },
    {
      event: "table-done",
      path: "Suite.Child",
      origin: "Library",
      originPath: "Suite.Library",
      block: {
        name: "script",
        rows: [{ cells: [
          { symbol: "SECRET_token", value: "hidden" },
          { symbol: "count", value: "4", expected: "$count=" },
          { symbol: "count", value: "1", expected: "$count==" },
          { symbol: "plain" },
          { symbol: "SECRETx", value: "shown", expected: "$SECRETx" },
        ] }],
      },
    },
  ]);
  const cells = view.results.querySelectorAll("td");
  assert.equal(cells[0].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"*****\">$SECRET_token</span>");
  assert.equal(cells[0].innerHTML.includes("hidden"), false);
  assert.equal(cells[1].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"4\">$count=</span>");
  assert.equal(cells[1].innerHTML.includes("<-["), false);
  assert.equal(cells[2].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"1\">$count</span>");
  assert.equal(cells[3].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"\">$plain</span>");
  assert.equal(cells[4].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"shown\">$SECRETx</span>");
  assert.equal(view.results.querySelector("a").textContent, "Library");
});

test("a symbol cell keeps an error beside the name", () => {
  const view = render([
    { event: "page-started", path: "Suite.Page" },
    {
      event: "table-done",
      path: "Suite.Page",
      block: { rows: [{ cells: [{ symbol: "count", value: "4", error: { message: "<boom>" } }] }] },
    },
  ]);
  assert.equal(view.results.querySelector("td").innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"4\">$count</span> &lt;boom&gt;");
});

test("several symbols in one cell hover their own values", () => {
  const hobbs = "{\"status\":\"rejected\",\"reason\":\"Hobbs in 5815.0 is less than Hobbs out 5815.7\"}";
  const view = render([
    { event: "page-started", path: "Suite.Page" },
    {
      event: "table-done",
      path: "Suite.Page",
      block: {
        rows: [{ cells: [
          { status: "symbol", symbol: "C1", expected: "$C1=", value: hobbs },
          { value: "prefix $A->[1] and $B<-[2]" },
          { value: "seen $list->[[a, b]]!" },
          { value: "$Q->[\"hi\"]" },
          { value: "$S->[<b>]" },
          { value: "$N->[a\nb]" },
          { value: "$R->[a\r\nb]" },
          { value: "$Amp->[a&b]" },
          { value: "$A0->[0]" },
          { value: "$A1->[9]" },
          { value: "$A9->[9]" },
          { value: "$A_b->[1]" },
          { value: "$`SECRET_token`->[hidden]" },
          { value: "$\u00e9->[noir]" },
          { value: "$`hobbs out`->[5]" },
          { value: "$SECRET_token->[hidden] $count->[4]" },
          { value: "$A->[no end" },
          { value: "ends $" },
          { value: "see $Name please" },
          { value: "$5->[9]" },
          { value: "cost $5 then $A->[1]" },
          { value: "$``->[x]" },
          { value: "1 < 0" },
          { status: "fail", actual: "no", expected: "prefix $A->[1]" },
          { symbol: "C1", expected: "not a symbol", value: "7" },
        ] }],
      },
    },
  ]);
  const cells = view.results.querySelectorAll("td");
  const title = hobbs.replace(/"/g, "&quot;");
  assert.equal(cells[0].innerHTML, `<span class="symbol" tabindex="0" data-value="${title}">$C1=</span>`);
  assert.equal(cells[0].innerHTML.includes("<-["), false);
  assert.equal(cells[1].innerHTML, "prefix <span class=\"symbol\" tabindex=\"0\" data-value=\"1\">$A</span> and <span class=\"symbol\" tabindex=\"0\" data-value=\"2\">$B</span>");
  assert.equal(cells[2].innerHTML, "seen <span class=\"symbol\" tabindex=\"0\" data-value=\"[a, b]\">$list</span>!");
  assert.equal(cells[3].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"&quot;hi&quot;\">$Q</span>");
  assert.equal(cells[4].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"&lt;b&gt;\">$S</span>");
  assert.equal(cells[5].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"a&#10;b\">$N</span>");
  assert.equal(cells[6].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"a&#13;&#10;b\">$R</span>");
  assert.equal(cells[7].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"a&amp;b\">$Amp</span>");
  assert.equal(cells[8].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"0\">$A0</span>");
  assert.equal(cells[9].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"9\">$A1</span>");
  assert.equal(cells[10].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"9\">$A9</span>");
  assert.equal(cells[11].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"1\">$A_b</span>");
  assert.equal(cells[12].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"*****\">$`SECRET_token`</span>");
  assert.equal(cells[12].innerHTML.includes("hidden"), false);
  assert.equal(cells[13].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"noir\">$\u00e9</span>");
  assert.equal(cells[14].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"5\">$`hobbs out`</span>");
  assert.equal(cells[15].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"*****\">$SECRET_token</span> <span class=\"symbol\" tabindex=\"0\" data-value=\"4\">$count</span>");
  assert.equal(cells[15].innerHTML.includes("hidden"), false);
  assert.equal(cells[16].textContent, "$A->[no end");
  assert.equal(cells[16].innerHTML, undefined);
  assert.equal(cells[17].textContent, "ends $");
  assert.equal(cells[17].innerHTML, undefined);
  assert.equal(cells[18].textContent, "see $Name please");
  assert.equal(cells[18].innerHTML, undefined);
  assert.equal(cells[19].textContent, "$5->[9]");
  assert.equal(cells[19].innerHTML, undefined);
  assert.equal(cells[20].innerHTML, "cost $5 then <span class=\"symbol\" tabindex=\"0\" data-value=\"1\">$A</span>");
  assert.equal(cells[21].textContent, "$``->[x]");
  assert.equal(cells[21].innerHTML, undefined);
  assert.equal(cells[22].textContent, "1 < 0");
  assert.equal(cells[22].innerHTML, undefined);
  assert.equal(cells[23].innerHTML, "<span class=\"fail\">[no] expected [prefix <span class=\"symbol\" tabindex=\"0\" data-value=\"1\">$A</span>]</span>");
  assert.equal(cells[24].innerHTML, "<span class=\"symbol\" tabindex=\"0\" data-value=\"7\">$C1</span>");
  const css = fs.readFileSync(cssPath, "utf8");
  assert.match(css, /span\.symbol \{[^}]*border-bottom:[^}]*dotted/);
  assert.match(css, /span\.symbol \{[^}]*cursor:\s*help/);
  assert.match(css, /\.symbol-tip \{[^}]*position:\s*fixed/);
  assert.match(css, /\.symbol-tip \{[^}]*white-space:\s*pre-wrap/);
  assert.match(css, /\.symbol-tip\.shown \{[^}]*display:\s*block/);
  assert.equal(cells[0].innerHTML.includes("title="), false);
});

test("a symbol tooltip shows at once and is not clipped to the cell", () => {
  const view = render([
    { event: "page-started", path: "Suite.Page" },
    { event: "table-done", path: "Suite.Page", block: { rows: [{ cells: [{ value: "x" }] }] } },
  ]);
  const span = createElement("span");
  span.className = "symbol";
  span.setAttribute("tabindex", "0");
  span.setAttribute("data-value", "{\n\"status\": \"rejected\"}");
  span.box = { left: 12, top: 8, right: 40, bottom: 20, width: 28, height: 12 };
  view.results.appendChild(span);

  view.document.dispatchEvent({ type: "mouseover" });
  view.document.dispatchEvent({ type: "mouseover", target: {} });
  view.document.dispatchEvent({ type: "mouseout" });
  view.document.dispatchEvent({ type: "mouseout", target: {} });
  assert.equal(view.document.getElementById("symbol-tip"), null);

  const bare = createElement("span");
  bare.className = "symbol";
  view.document.dispatchEvent({ type: "mouseover", target: bare });
  assert.equal(view.document.getElementById("symbol-tip"), null);

  view.document.dispatchEvent({ type: "mouseout", target: span });
  view.document.dispatchEvent({ type: "mouseover", target: span });
  const tip = view.document.getElementById("symbol-tip");
  assert.equal(tip.textContent, "{\n\"status\": \"rejected\"}");
  assert.equal(tip.classList.contains("shown"), true);
  assert.equal(tip.parentNode, view.document.body);
  assert.equal(tip.style.left, "12px");
  assert.equal(tip.style.top, "24px");
  assert.equal(span.getAttribute("title"), undefined);

  view.document.dispatchEvent({ type: "mouseover", target: span });
  assert.equal(view.document.getElementById("symbol-tip"), tip);

  const child = createElement("span");
  span.appendChild(child);
  view.document.dispatchEvent({ type: "mouseout", target: span, relatedTarget: child });
  assert.equal(tip.classList.contains("shown"), true);
  view.document.dispatchEvent({ type: "mouseout", target: span, relatedTarget: view.document.body });
  assert.equal(tip.classList.contains("shown"), false);

  view.document.dispatchEvent({ type: "focusin", target: span });
  assert.equal(tip.classList.contains("shown"), true);
  view.document.dispatchEvent({ type: "focusout", target: span });
  assert.equal(tip.classList.contains("shown"), false);
});

test("a symbol tooltip that only touches the window edge stays put", () => {
  const view = render([]);
  const span = createElement("span");
  span.className = "symbol";
  span.setAttribute("data-value", "edge");
  span.box = { left: 10, top: 10, right: 40, bottom: 20, width: 30, height: 10 };
  const realCreate = view.document.createElement;
  view.document.createElement = (tag) => {
    const el = realCreate(tag);
    if (tag === "div") {
      el.getBoundingClientRect = () => ({
        left: 10, top: 24, right: 800, bottom: 600, width: 100, height: 20,
      });
    }
    return el;
  };
  view.window.innerWidth = 800;
  view.window.innerHeight = 600;
  view.document.dispatchEvent({ type: "mouseover", target: span });
  const tip = view.document.getElementById("symbol-tip");
  assert.equal(tip.style.left, "10px");
  assert.equal(tip.style.top, "24px");
});

test("a symbol tooltip moves back inside the window", () => {
  const view = render([]);
  const span = createElement("span");
  span.className = "symbol";
  span.setAttribute("data-value", "012345678901234567890123456789");
  span.box = { left: 760, top: 560, right: 790, bottom: 580, width: 30, height: 20 };
  const realCreate = view.document.createElement;
  view.document.createElement = (tag) => {
    const el = realCreate(tag);
    if (tag === "div") {
      el.getBoundingClientRect = () => ({
        left: 760, top: 584, right: 1040, bottom: 640, width: 280, height: 56,
      });
    }
    return el;
  };
  view.window.innerWidth = 800;
  view.window.innerHeight = 600;
  view.document.dispatchEvent({ type: "mouseover", target: span });
  const tip = view.document.getElementById("symbol-tip");
  assert.equal(tip.style.left, "516px");
  assert.equal(tip.style.top, "500px");
});

test("a scenario call spans the widest row in its own table", () => {
  const view = render([
    { event: "page-started", path: "Suite.Page" },
    {
      event: "table-done",
      path: "Suite.Page",
      block: {
        name: "script",
        rows: [
          { cells: [{ value: "a" }, { value: "b" }, { value: "c" }, { value: "d" }] },
          {
            cells: [{ value: "greet" }, { value: "world" }],
            scenario: {
              blocks: [{
                name: "script",
                rows: [
                  { cells: [{ value: "x" }, { value: "y" }, { value: "z" }] },
                  { cells: [{ value: "inner" }], scenario: { blocks: [] } },
                ],
              }],
            },
          },
        ],
      },
    },
  ]);
  const calls = view.results.querySelectorAll("details.scenario-call");
  assert.equal(calls.length, 2);
  assert.equal(calls[0].parentNode.colSpan, 4);
  assert.equal(calls[1].parentNode.colSpan, 3);
  assert.equal(calls[0].parentNode.parentNode.querySelector("table.scenario-line"), calls[0].querySelector("table.scenario-line"));
});

test("output lands on the open page, on the results root, or nowhere", () => {
  const onPage = render([
    { event: "page-started", path: "Suite.Page" },
    { event: "output", text: "boom" },
  ]);
  const pageNote = onPage.results.querySelector("p.error");
  assert.equal(pageNote.textContent, "boom");
  assert.equal(pageNote.parentNode.tagName, "SECTION");

  const onRoot = render([{ event: "output" }]);
  const rootNote = onRoot.results.querySelector("p.error");
  assert.equal(rootNote.textContent, "");
  assert.equal(rootNote.parentNode.id, "test-results");

  const dropped = render([{ event: "output", text: "gone" }], (next) => {
    next.results.remove();
  });
  assert.equal(dropped.document.querySelector("p.error"), null);
});

test("killed and survived mutants color the suite row and a one-page summary", () => {
  const css = fs.readFileSync(cssPath, "utf8");
  assert.match(css, /\.killed\s*\{[^}]*background:\s*#dfd/);
  assert.match(css, /\.survived\s*\{[^}]*background:\s*#fdd/);
  assert.match(css, /\.pass\s*\{[^}]*background:\s*#cfc/);
  assert.match(css, /\.fail\s*\{[^}]*background:\s*#fcc/);

  const suite = render([
    { event: "run-started", pages: 2, root: "Suite" },
    { event: "page-started", path: "Suite.Killed" },
    {
      event: "table-done",
      path: "Suite.Killed",
      block: { name: "script", rows: [{ cells: [{ status: "fail", expected: "ok", actual: "bad" }] }] },
    },
    {
      event: "page-done",
      path: "Suite.Killed",
      status: "killed",
      counts: { right: 0, wrong: 1, ignored: 0, exceptions: 0 },
      index: 1,
      pages: 2,
    },
    { event: "page-started", path: "Suite.Survived" },
    {
      event: "table-done",
      path: "Suite.Survived",
      block: { name: "script", rows: [{ cells: [{ status: "pass", expected: "ok", actual: "ok" }] }] },
    },
    {
      event: "page-done",
      path: "Suite.Survived",
      status: "survived",
      counts: { right: 1, wrong: 0, ignored: 0, exceptions: 0 },
      index: 2,
      pages: 2,
    },
    { event: "run-done", summary: "1 right, 1 wrong, 0 ignored, 0 exceptions", status: "fail" },
  ]);
  const rows = suite.summaries.querySelector("table.suite-summary").querySelector("tbody").children;
  assert.ok(classes(rows[0]).includes("killed"));
  assert.ok(classes(rows[1]).includes("survived"));
  assert.equal(suite.results.querySelector("td.fail").className, "fail");
  assert.equal(suite.results.querySelector("td.pass").className, "pass");
  assert.equal(suite.summary.className, "fail");
  assert.equal(suite.document.getElementById("progressBar").className, "fail");

  const killed = render([
    { event: "run-started", pages: 1, root: "Killed" },
    { event: "page-started", path: "Killed" },
    {
      event: "page-done",
      path: "Killed",
      status: "killed",
      counts: { right: 0, wrong: 1, ignored: 0, exceptions: 0 },
      index: 1,
      pages: 1,
    },
    { event: "run-done", summary: "0 right, 1 wrong, 0 ignored, 0 exceptions", status: "pass" },
  ]);
  assert.equal(killed.summary.className, "killed");
  assert.equal(killed.document.getElementById("progressBar").className, "killed");

  const survived = render([
    { event: "run-started", pages: 1, root: "Survived" },
    { event: "page-started", path: "Survived" },
    {
      event: "page-done",
      path: "Survived",
      status: "survived",
      counts: { right: 1, wrong: 0, ignored: 0, exceptions: 0 },
      index: 1,
      pages: 1,
    },
    { event: "run-done", summary: "1 right, 0 wrong, 0 ignored, 0 exceptions", status: "fail" },
  ]);
  assert.equal(survived.summary.className, "survived");
  assert.equal(survived.document.getElementById("progressBar").className, "survived");
});

test("a finished run replaces the summary and shows the menu", () => {
  const view = render([
    { event: "page-started", path: "Suite.Page" },
    { event: "run-done", summary: "1 right", status: "pass" },
  ], (next) => {
    const menu = createElement("div");
    menu.id = "test-menu";
    menu.className = "hidden";
    next.document.body.appendChild(menu);
  });
  assert.equal(view.summary.textContent, "1 right");
  assert.equal(view.summary.className, "pass");
  assert.ok(!classes(view.document.getElementById("test-menu")).includes("hidden"));
  assert.equal(view.onbeforeunload(), undefined);
});

test("a finished run can have a summary with no status and no summary element", () => {
  const missing = render(
    [{ event: "run-done", summary: "done" }],
    (next) => next.summary.remove(),
  );
  assert.equal(missing.document.getElementById("test-summary"), null);

  const unstyled = render([{ event: "run-done", summary: "done" }]);
  assert.equal(unstyled.summary.textContent, "done");
  assert.equal(unstyled.summary.className, "");
});

test("leaving during a run warns, and leaving after it does not", () => {
  const running = render([{ event: "page-started", path: "Suite.Page" }]);
  assert.match(running.onbeforeunload(), /currently running/);
});

test("stored events are applied when the page loads", () => {
  const view = render([], (next) => {
    const source = createElement("script");
    source.id = "agnesse-events";
    source.textContent = `\n${JSON.stringify({ event: "page-started", path: "Suite.Page" })}\n   \n`;
    next.document.body.appendChild(source);
  });
  assert.equal(view.results.querySelector("h2").textContent, "Suite.Page");
});

test("render events retargets a node and applies each event", () => {
  const view = render([]);
  const target = createElement("div");
  target.id = "elsewhere";
  view.results.remove();
  view.document.body.appendChild(target);
  view.resultsApi.renderEvents([{ event: "page-started", path: "Suite.Page" }], target);
  assert.equal(target.id, "test-results");
  assert.equal(target.querySelector("h2").textContent, "Suite.Page");

  const same = createElement("div");
  same.id = "test-results";
  view.resultsApi.renderEvents([], same);
  assert.equal(same.id, "test-results");
  view.resultsApi.renderEvents([], null);
});

function navControl(id, className) {
  const el = createElement(id === "error-nav-text" ? "input" : "button");
  el.id = id;
  if (className) {
    el.className = className;
  }
  return el;
}

test("error navigation opens a section and leaves a scenario call collapsed", () => {
  const view = render([
    { event: "page-started", path: "Suite.Child" },
    {
      event: "table-done",
      path: "Suite.Child",
      origin: "SetUp",
      block: {
        name: "script",
        rows: [{ cells: [{ value: "fails" }], scenario: {
          status: "fail",
          blocks: [{ name: "script", status: "fail", rows: [{ cells: [
            { status: "fail", actual: "no", expected: "yes" },
          ] }] }],
        } }],
      },
    },
    { event: "run-done" },
  ], (next) => {
    next.document.body.appendChild(navControl("error-nav-text"));
    next.document.body.appendChild(navControl("error-nav-max"));
    next.document.body.appendChild(navControl("error-nav", "hidden"));
    next.document.body.appendChild(navControl("error-nav-prev"));
    next.document.body.appendChild(navControl("error-nav-next"));
  });
  const section = view.results.querySelector("details.agnesse-section");
  const call = view.results.querySelector("details.scenario-call");
  assert.equal(section.open, true);
  assert.ok(!call.open);
});

test("error navigation walks failing cells and opens their section", () => {
  const view = render([
    { event: "page-started", path: "Suite.Child" },
    {
      event: "table-done",
      path: "Suite.Child",
      block: { name: "script", rows: [{ cells: [{ status: "fail", expected: "no" }] }] },
    },
    {
      event: "table-done",
      path: "Suite.Child",
      origin: "Library",
      originPath: "Suite.Library",
      block: { name: "script", rows: [{ cells: [{ status: "error", expected: "bad" }] }] },
    },
    { event: "run-done" },
  ], (next) => {
    next.document.body.appendChild(navControl("error-nav-text"));
    next.document.body.appendChild(navControl("error-nav-max"));
    next.document.body.appendChild(navControl("error-nav", "hidden"));
    next.document.body.appendChild(navControl("error-nav-prev"));
    next.document.body.appendChild(navControl("error-nav-next"));
  });
  const cells = view.results.querySelectorAll("td.fail, td.error");
  const field = view.document.getElementById("error-nav-text");
  const prev = view.document.getElementById("error-nav-prev");
  const next = view.document.getElementById("error-nav-next");
  assert.equal(view.document.getElementById("error-nav-max").textContent, "2");
  assert.ok(!classes(view.document.getElementById("error-nav")).includes("hidden"));
  assert.equal(field.value, "1");
  assert.equal(cells[0].scrolled.block, "center");
  assert.ok(classes(cells[0]).includes("selected-error"));
  assert.equal(cells[0].closest("details"), null);

  next.onclick();
  assert.equal(field.value, "2");
  assert.ok(!classes(cells[0]).includes("selected-error"));
  assert.ok(classes(cells[1]).includes("selected-error"));
  assert.equal(cells[1].closest("details").open, true);

  next.onclick();
  assert.equal(field.value, "1");
  prev.onclick();
  assert.equal(field.value, "2");
});

test("error navigation stops when there is no field or no failure", () => {
  const noField = render([
    { event: "page-started", path: "Suite.Child" },
    {
      event: "table-done",
      path: "Suite.Child",
      block: { name: "script", rows: [{ cells: [{ status: "fail", expected: "no" }] }] },
    },
    { event: "run-done" },
  ]);
  assert.equal(noField.document.getElementById("error-nav-text"), null);

  const noErrors = render([{ event: "run-done" }], (next) => {
    next.document.body.appendChild(navControl("error-nav-text"));
  });
  assert.equal(noErrors.document.getElementById("error-nav-text").value, undefined);
});
