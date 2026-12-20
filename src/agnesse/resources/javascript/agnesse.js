const summaryColumns = function () {
  return ["right", "wrong", "ignored", "exceptions"];
};

const summaryCount = function (value) {
  if (!value) {
    return 0;
  }
  return value;
};

const countSource = function (counts) {
  return counts || {};
};

const summaryCounts = function (counts) {
  var columns = summaryColumns();
  var values = [];
  var source = countSource(counts);
  for (var i = 0; i < columns.length; i++) {
    values.push(summaryCount(source[columns[i]]));
  }
  return values;
};

const leafName = function (path) {
  var parts = path.split(".");
  return parts[parts.length - 1];
};

const namedWhenRooted = function (path, root) {
  if (path === root) {
    return "(" + leafName(path) + ")";
  }
  return path;
};

const nameUnderRoot = function (path, root) {
  var prefix = root + ".";
  if (path.indexOf(prefix) === 0) {
    return path.substring(prefix.length);
  }
  return namedWhenRooted(path, root);
};

const hasPageAndRoot = function (path, root) {
  return path && root;
};

const relativePageName = function (path, root) {
  if (hasPageAndRoot(path, root)) {
    return nameUnderRoot(path, root);
  }
  return textOrEmpty(path);
};

const summaryHref = function (path) {
  if (!path) {
    return "";
  }
  return "/" + path;
};

const textOrEmpty = function (value) {
  return value || "";
};

const summaryPage = function (event) {
  return {
    counts: summaryCounts(event.counts),
    path: textOrEmpty(event.path),
    status: textOrEmpty(event.status)
  };
};

const summaryCell = function (doc, tag, className, text) {
  var node = doc.createElement(tag);
  node.className = className;
  node.textContent = text;
  return node;
};

const summaryHeader = function (doc) {
  var head = doc.createElement("thead");
  var row = doc.createElement("tr");
  var columns = summaryColumns();
  for (var i = 0; i < columns.length; i++) {
    row.appendChild(summaryCell(doc, "th", "count", columns[i]));
  }
  row.appendChild(summaryCell(doc, "th", "", "test"));
  head.appendChild(row);
  return head;
};

const ensureSummaryTable = function (doc, list) {
  var table = list.querySelector("table.suite-summary");
  if (table) {
    return table;
  }
  table = doc.createElement("table");
  table.className = "suite-summary";
  table.appendChild(summaryHeader(doc));
  table.appendChild(doc.createElement("tbody"));
  list.appendChild(table);
  return table;
};

const summaryNameCell = function (doc, path, root) {
  var cell = doc.createElement("td");
  var link = doc.createElement("a");
  link.href = summaryHref(path);
  link.textContent = relativePageName(path, root);
  cell.appendChild(link);
  return cell;
};

const appendSummaryRow = function (doc, table, event, root) {
  var done = summaryPage(event);
  var row = doc.createElement("tr");
  row.className = done.status;
  for (var i = 0; i < done.counts.length; i++) {
    row.appendChild(summaryCell(doc, "td", "count", String(done.counts[i])));
  }
  row.appendChild(summaryNameCell(doc, done.path, root));
  table.querySelector("tbody").appendChild(row);
  return row;
};

const setOpen = function (details, open) {
  details.open = open;
  var marker = details.querySelector(".disclosure");
  if (!marker) return;
  marker.setAttribute("aria-expanded", open ? "true" : "false");
};

const wireDisclosure = function (marker) {
  if (marker.wiredDisclosure) return;
  marker.wiredDisclosure = true;
  marker.addEventListener("click", function () {
    var details = this.closest("details");
    setOpen(details, !details.open);
  });
};

const escapeHtml = function (value) {
  return String(value)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;");
};

const orEmpty = function (value) {
  if (value) return value;
  return "";
};

const escapeAttr = function (value) {
  return escapeHtml(value).replace(/"/g, "&quot;").replace(/\r/g, "&#13;").replace(/\n/g, "&#10;");
};

const symbolSpan = function (visible, value) {
  return "<span class=\"symbol\" tabindex=\"0\" data-value=\"" + escapeAttr(value) + "\">"
    + escapeHtml(visible) + "</span>";
};

const symbolFrom = function (event) {
  var target = event.target;
  if (!target || !target.closest) return null;
  return target.closest("span.symbol");
};

const symbolValue = function (span) {
  if (!span || !span.getAttribute) return null;
  var value = span.getAttribute("data-value");
  if (value == null) return null;
  return value;
};

const tipNode = function () {
  var tip = document.getElementById("symbol-tip");
  if (tip) return tip;
  tip = document.createElement("div");
  tip.id = "symbol-tip";
  tip.className = "symbol-tip";
  tip.setAttribute("role", "tooltip");
  document.body.appendChild(tip);
  return tip;
};

const moveTip = function (tip, anchor) {
  tip.style.left = anchor.left + "px";
  tip.style.top = (anchor.bottom + 4) + "px";
  fitTip(tip, anchor);
};

const fitTip = function (tip, anchor) {
  var box = tip.getBoundingClientRect();
  if (box.right > window.innerWidth) {
    tip.style.left = Math.max(4, window.innerWidth - box.width - 4) + "px";
  }
  if (box.bottom > window.innerHeight) {
    tip.style.top = Math.max(4, anchor.top - box.height - 4) + "px";
  }
};

const showSymbolTip = function (span) {
  var value = symbolValue(span);
  if (value == null) return;
  var tip = tipNode();
  tip.textContent = value;
  tip.classList.add("shown");
  moveTip(tip, span.getBoundingClientRect());
};

const hideSymbolTip = function (span, next) {
  if (!span) return;
  if (next && span.contains && span.contains(next)) return;
  var tip = document.getElementById("symbol-tip");
  if (!tip) return;
  tip.classList.remove("shown");
};

const onSymbolOver = function (event) {
  showSymbolTip(symbolFrom(event));
};

const onSymbolOut = function (event) {
  hideSymbolTip(symbolFrom(event), event.relatedTarget);
};

const secretName = function (name) {
  return name.indexOf("SECRET_") === 0;
};

const shownValue = function (name, value) {
  if (secretName(name)) return "*****";
  return value == null ? "" : String(value);
};

const assigns = function (trimmed, token) {
  return trimmed.indexOf(token) === 0 && trimmed.substring(token.length).trim() === "=";
};

const spelling = function (name, written) {
  var token = "$" + name;
  var trimmed = orEmpty(written).trim();
  if (trimmed === token || assigns(trimmed, token)) return trimmed;
  return token;
};

const assignedHtml = function (cell) {
  return symbolSpan(spelling(cell.symbol, cell.expected), shownValue(cell.symbol, cell.value));
};

const letter = function (ch) {
  return /^\p{L}$/u.test(ch);
};

const nameChar = function (ch) {
  return letter(ch) || (ch >= "0" && ch <= "9") || ch === "_";
};

const quotedName = function (raw, start) {
  var end = raw.indexOf("`", start + 1);
  if (String(end) === "-1") return null;
  var name = raw.substring(start + 1, end);
  if (name === "") return null;
  return { name: name, end: end + 1, quoted: true };
};

const plainName = function (raw, start) {
  if (start === raw.length || !letter(raw.charAt(start))) return null;
  var end = start;
  while (end !== raw.length && nameChar(raw.charAt(end))) end += 1;
  return { name: raw.substring(start, end), end: end, quoted: false };
};

const readName = function (raw, start) {
  if (start === raw.length) return null;
  if (raw.charAt(start) === "`") return quotedName(raw, start);
  return plainName(raw, start);
};

const arrowAt = function (raw, at) {
  var arrow = raw.substring(at, at + 3);
  if (arrow === "<-[" || arrow === "->[") return at + 2;
  return null;
};

const bracketDelta = function (ch) {
  if (ch === "[") return 1;
  if (ch === "]") return -1;
  return 0;
};

const closeBracket = function (raw, open) {
  var depth = 0;
  var i = open;
  while (i !== raw.length) {
    depth += bracketDelta(raw.charAt(i));
    if (depth === 0) return i;
    i += 1;
  }
  return null;
};

const symbolVisible = function (named) {
  if (named.quoted) return "$`" + named.name + "`";
  return "$" + named.name;
};

const takeSymbol = function (raw, dollar) {
  var named = readName(raw, dollar + 1);
  if (named == null) return null;
  var bracket = arrowAt(raw, named.end);
  if (bracket == null) return null;
  var close = closeBracket(raw, bracket);
  if (close == null) return null;
  return {
    name: named.name,
    visible: symbolVisible(named),
    value: raw.substring(bracket + 1, close),
    next: close + 1
  };
};

const renderSymbols = function (raw) {
  if (!raw) return null;
  var html = "";
  var cursor = 0;
  var found = false;
  while (cursor !== raw.length) {
    var dollar = raw.indexOf("$", cursor);
    if (dollar === -1) {
      html += escapeHtml(raw.substring(cursor));
      break;
    }
    var taken = takeSymbol(raw, dollar);
    if (!taken) {
      html += escapeHtml(raw.substring(cursor, dollar + 1));
      cursor = dollar + 1;
    } else {
      html += escapeHtml(raw.substring(cursor, dollar));
      html += symbolSpan(taken.visible, shownValue(taken.name, taken.value));
      cursor = taken.next;
      found = true;
    }
  }
  if (!found) return null;
  return html;
};

const embed = function (raw) {
  var symbols = renderSymbols(raw);
  if (symbols != null) return symbols;
  return escapeHtml(raw);
};

const cellStatus = function (cell) {
  if (cell.status) return cell.status;
  if (cell.error) return "error";
  return "";
};

const comparedText = function (status, actual, expected) {
  if (status !== "fail" && status !== "error") return "";
  if (!actual || !expected || actual === expected) return "";
  return "<span class=\"" + status + "\">[" + embed(actual) + "] expected ["
    + embed(expected) + "]</span>";
};

const words = function (cell) {
  if (cell.value) return cell.value;
  var actual = orEmpty(cell.actual);
  var expected = orEmpty(cell.expected);
  if (cellStatus(cell) === "ignore" && expected && actual && actual !== expected) {
    return expected + " " + actual;
  }
  if (actual) return actual;
  return expected;
};

const plainText = function (cell) {
  var compared = comparedText(cellStatus(cell), orEmpty(cell.actual), orEmpty(cell.expected));
  if (compared) return compared;
  var raw = words(cell);
  var symbols = renderSymbols(raw);
  if (symbols != null) return symbols;
  return raw;
};

const symbolMarkup = function (body) {
  return typeof body === "string" && body.indexOf("<span class=\"symbol\"") !== -1;
};

const withError = function (body, cell) {
  var message = cell.error ? cell.error.message : "";
  if (!message) return body;
  if (!body) return message;
  if (symbolMarkup(body)) return body + " " + escapeHtml(message);
  return body + " " + message;
};

const text = function (cell) {
  if (cell.symbol) return withError(assignedHtml(cell), cell);
  return withError(plainText(cell), cell);
};

const colorExpectation = function (cells, painted) {
  var last = painted[painted.length - 1];
  if (!last || last.className) return;
  if (text(cells[0]) !== "ensure" && text(cells[0]) !== "reject") return;
  last.className = orEmpty(cells[0].status);
};

const wireDisclosures = function (scope) {
  var markers = scope.querySelectorAll(".disclosure");
  for (var i = 0; i < markers.length; i++) {
    wireDisclosure(markers[i]);
  }
};

(function () {
  var SECTIONS = { SetUp: 1, TearDown: 1, SuiteSetUp: 1, SuiteTearDown: 1, ScenarioLibrary: 1 };
  var pageRoot = null;
  var title = "";
  var details = null;
  var blocks = [];
  var totals = { right: 0, wrong: 0, exceptions: 0, ignored: 0 };
  var worst = "pass";
  var pagesTotal = 0;
  var pagesFinished = 0;
  var barFailed = false;
  var suiteRoot = "";

  function shouldOpen(list) {
    for (var i = 0; i < list.length; i++) {
      if (trouble(list[i])) return true;
    }
    return false;
  }

  function trouble(block) {
    var status = block.status || "";
    if (status === "fail" || status === "error" || status === "table-failure") return true;
    var rows = block.rows || [];
    for (var r = 0; r < rows.length; r++) {
      var row = rows[r];
      var cells = row.cells || [];
      for (var c = 0; c < cells.length; c++) {
        var cell = cells[c];
        if (cell.status === "fail" || cell.status === "error" || cell.error) return true;
      }
      var scenario = row.scenario;
      if (scenario && shouldOpen(scenario.blocks || [])) return true;
    }
    return false;
  }

  function shownHtml(value) {
    if (typeof value !== "string" || value.charAt(0) !== "<") return false;
    var pattern = "^<(p|hr|pre|ul|ol|dl|div|h[1-6]|hgroup|address|blockquote|ins|del|object|map|"
      + "video|audio|figure|table|fieldset|canvas|a|em|strong|small|mark|abbr|dfn|i|b|s|u|code|var|"
      + "samp|kbd|sup|sub|q|cite|span|br|img|embed|label|output|datalist|progress|command|time|meter)"
      + "([ >][\\s\\S]*</\\1>|[^>]*/>)$";
    return new RegExp(pattern, "i").test(value);
  }

  function rich(value) {
    if (shownHtml(value)) return true;
    return symbolMarkup(value);
  }

  function paint(node, value) {
    if (rich(value)) {
      node.innerHTML = value;
      return;
    }
    if (value != null) node.textContent = value;
  }

  function el(name, className, textValue) {
    var node = document.createElement(name);
    if (className) node.className = className;
    if (textValue != null) node.textContent = textValue;
    return node;
  }

  function tableWidth(rows) {
    var width = 1;
    rows.forEach(function (row) {
      var count = (row.cells || []).length;
      if (count > width) width = count;
    });
    return width;
  }

  function renderBlock(block) {
    var type = block.name ? " " + block.name : "";
    var table = el("table", "agnesse-table" + type);
    var rows = block.rows || [];
    var width = tableWidth(rows);
    rows.forEach(function (row) {
      table.appendChild(row.scenario ? scenarioRow(row, width) : plainRow(row));
    });
    return table;
  }

  function plainRow(row) {
    var tr = document.createElement("tr");
    var painted = [];
    (row.cells || []).forEach(function (cell) {
      painted.push(paintCell(tr, cell));
    });
    colorExpectation(row.cells || [], painted);
    return tr;
  }

  function paintCell(tr, cell) {
    var status = cell.status || (cell.error ? "error" : "");
    var td = el("td", status, null);
    paint(td, text(cell));
    tr.appendChild(td);
    return td;
  }

  function scenarioRow(row, width) {
    var details = el("details", scenarioClass(row.scenario.status));
    var summary = el("summary");
    var button = el("button", "scenario-toggle", null);
    button.setAttribute("type", "button");
    button.setAttribute("aria-expanded", "false");
    button.appendChild(el("span", "when-closed", "▸"));
    button.appendChild(el("span", "when-open", "▾"));
    summary.appendChild(button);
    var line = el("table", "agnesse-table scenario-line");
    line.appendChild(plainRow(row));
    summary.appendChild(line);
    details.appendChild(summary);
    var body = el("div", "scenario-body");
    (row.scenario.blocks || []).forEach(function (child) {
      body.appendChild(renderBlock(child));
    });
    details.appendChild(body);
    var td = el("td", "", null);
    td.colSpan = width;
    td.appendChild(details);
    var tr = document.createElement("tr");
    tr.appendChild(td);
    return tr;
  }

  function scenarioClass(status) {
    if (status === "pass" || status === "fail" || status === "error") {
      return "scenario-call " + status;
    }
    return "scenario-call";
  }

  function toggleScenario(event) {
    var target = event.target;
    if (!target || !target.closest) return;
    var button = target.closest(".scenario-toggle");
    if (!button) return;
    var details = button.closest("details");
    if (!details) return;
    if (event.preventDefault) event.preventDefault();
    if (event.stopPropagation) event.stopPropagation();
    details.open = !details.open;
    button.setAttribute("aria-expanded", details.open ? "true" : "false");
  }

  function sectionHref(event, title) {
    if (title !== event.origin) return "";
    return event.originPath;
  }

  function sectionSummary(event, title) {
    var summary = el("summary");
    var marker = el("button", "disclosure", ">");
    marker.setAttribute("type", "button");
    marker.setAttribute("aria-expanded", "false");
    wireDisclosure(marker);
    summary.appendChild(marker);
    var href = sectionHref(event, title);
    if (href) {
      var link = el("a", "", title);
      link.href = href;
      summary.appendChild(link);
    } else {
      summary.appendChild(document.createTextNode(title));
    }
    return summary;
  }

  function sectionTitle(event) {
    var origin = event.origin || "";
    var name = (event.block && event.block.name) || "";
    if (SECTIONS[origin]) return origin;
    if (name.toLowerCase() === "import") return "import";
    var leaf = (event.path || "").split(".").pop();
    if (origin && origin !== leaf) return origin;
    return "";
  }

  function closeSection() {
    title = "";
    details = null;
    blocks = [];
  }

  function root() {
    return document.getElementById("test-results");
  }

  function pageFailed(status) {
    return status === "fail" || status === "error" || status === "empty" || status === "survived";
  }

  function suiteStatus(status) {
    if (status === "killed") return "pass";
    if (status === "survived" || status === "empty") return "fail";
    return status || "pass";
  }

  function worse(status) {
    var incoming = pagesTotal === 1 ? (status || "pass") : suiteStatus(status);
    var current = worst || "pass";
    if (incoming === "error" || current === "error") return "error";
    if (incoming === "fail" || incoming === "survived" || current === "fail" || current === "survived") {
      return pagesTotal === 1 && (incoming === "survived" || current === "survived") ? "survived" : "fail";
    }
    if (pagesTotal === 1 && (incoming === "killed" || current === "killed")) return "killed";
    return "pass";
  }

  function summaryText() {
    return totals.right + " right, " + totals.wrong + " wrong, "
      + totals.exceptions + " exceptions";
  }

  function updateSummary(event) {
    var counts = event.counts || {};
    totals.right += counts.right || 0;
    totals.wrong += counts.wrong || 0;
    totals.exceptions += counts.exceptions || 0;
    totals.ignored += counts.ignored || 0;
    worst = worse(event.status || "");
    var summary = document.getElementById("test-summary");
    if (summary) {
      summary.textContent = summaryText();
      summary.className = worst;
    }
    var list = document.getElementById("test-summaries");
    if (list) {
      appendSummaryRow(document, ensureSummaryTable(document, list), event, suiteRoot);
    }
  }

  function progressBar() {
    var bar = document.getElementById("progressBar");
    if (bar) return bar;
    bar = el("div", "pass", "");
    bar.id = "progressBar";
    var summary = document.getElementById("test-summary");
    if (summary && summary.parentNode) summary.parentNode.insertBefore(bar, summary);
    return bar;
  }

  function paintProgress() {
    var bar = progressBar();
    if (!bar) return;
    var total = pagesTotal > 0 ? pagesTotal : 0;
    var percent = total === 0 ? 0 : (100 * pagesFinished / total);
    bar.style.width = percent + "%";
    if (pagesTotal === 1 && (worst === "killed" || worst === "survived")) {
      bar.className = worst;
    } else {
      bar.className = barFailed ? "fail" : "pass";
    }
    bar.textContent = "Running tests ... (" + pagesFinished + "/" + (total || 0) + ")";
  }

  function notePageFinished(event) {
    pagesFinished = event.index || pagesFinished + 1;
    if (event.pages) pagesTotal = event.pages;
    if (pageFailed(event.status)) barFailed = true;
    paintProgress();
  }

  function apply(event) {
    if (!event || !event.event) return;
    if (event.event === "run-started") {
      suiteRoot = event.root || "";
      pagesTotal = event.pages || 0;
      paintProgress();
    } else if (event.event === "page-started") {
      closeSection();
      var results = root();
      if (!results) return;
      pageRoot = el("section", "page-result");
      pageRoot.appendChild(el("h2", "", event.path || ""));
      results.appendChild(pageRoot);
      document.body.classList.add("test-running");
    } else if (event.event === "table-done" && pageRoot) {
      var next = sectionTitle(event);
      if (next !== title) {
        closeSection();
        title = next;
        if (title) {
          details = el("details", "agnesse-section agnesse-include");
          details.appendChild(sectionSummary(event, title));
          pageRoot.appendChild(details);
        }
      }
      var block = event.block || {};
      blocks.push(block);
      (details || pageRoot).appendChild(renderBlock(block));
      if (details && shouldOpen(blocks)) setOpen(details, true);
    } else if (event.event === "output") {
      var note = el("p", "error", event.text || "");
      if (pageRoot) pageRoot.appendChild(note);
      else if (root()) root().appendChild(note);
    } else if (event.event === "page-done") {
      closeSection();
      if (pageRoot) pageRoot.classList.add(event.status || "pass");
      updateSummary(event);
      notePageFinished(event);
      applyHidePassed();
    } else if (event.event === "run-done") {
      closeSection();
      if (event.summary) {
        var done = document.getElementById("test-summary");
        if (done) {
          done.textContent = event.summary;
          if (pagesTotal === 1 && (worst === "killed" || worst === "survived")) {
            done.className = worst;
          } else if (event.status) {
            done.className = event.status;
          }
        }
      }
      document.body.classList.remove("test-running");
      var menu = document.getElementById("test-menu");
      if (menu) menu.classList.remove("hidden");
      initErrorNav();
    }
  }

  function renderEvents(events, target) {
    if (target && target.id !== "test-results") {
      target.id = "test-results";
    }
    events.forEach(apply);
  }

  function initErrorNav() {
    var errors = Array.prototype.slice.call(document.querySelectorAll("#test-results td.fail, #test-results td.error"));
    var max = document.getElementById("error-nav-max");
    var field = document.getElementById("error-nav-text");
    var nav = document.getElementById("error-nav");
    if (!field || errors.length === 0) return;
    if (max) max.textContent = String(errors.length);
    if (nav) nav.classList.remove("hidden");
    var index = 0;
    function show(next) {
      if (errors[index]) errors[index].classList.remove("selected-error");
      index = (next + errors.length) % errors.length;
      var cell = errors[index];
      cell.classList.add("selected-error");
      var opened = cell.parentNode;
      while (opened) {
        if (opened.tagName === "DETAILS" && opened.className.indexOf("scenario-call") < 0) {
          setOpen(opened, true);
        }
        opened = opened.parentNode;
      }
      field.value = String(index + 1);
      cell.scrollIntoView({ block: "center" });
    }
    var prev = document.getElementById("error-nav-prev");
    var nextButton = document.getElementById("error-nav-next");
    if (prev) prev.onclick = function () { show(index - 1); };
    if (nextButton) nextButton.onclick = function () { show(index + 1); };
    show(0);
  }

  function rowPassed(row) {
    var cells = row.children;
    for (var i = 0; i < cells.length; i++) {
      if (cells[i].classList.contains("fail") || cells[i].classList.contains("error")) return false;
    }
    return true;
  }

  function pagePassed(status) {
    return status === "pass" || status === "killed";
  }

  function applyHidePassed() {
    var hide = document.getElementById("hidePassedTests");
    var checked = !!(hide && hide.checked);
    document.querySelectorAll("#test-results tr").forEach(function (row) {
      var passed = row.querySelector("td.pass") && rowPassed(row);
      row.classList.toggle("hidden", checked && passed);
    });
    document.querySelectorAll("#test-summaries tbody tr").forEach(function (row) {
      row.classList.toggle("hidden", checked && (row.classList.contains("pass") || row.classList.contains("killed")));
    });
    document.querySelectorAll("#test-results section.page-result").forEach(function (section) {
      var status = section.classList.contains("killed") ? "killed" : section.classList.contains("pass") ? "pass" : "";
      section.classList.toggle("hidden", checked && pagePassed(status));
    });
  }

  window.onbeforeunload = function () {
    if (document.body.classList.contains("test-running")) {
      return "There is a test or suite currently running.\nAre you sure you want to navigate away from this page?";
    }
  };

  document.addEventListener("click", toggleScenario);
  document.addEventListener("mouseover", onSymbolOver);
  document.addEventListener("mouseout", onSymbolOut);
  document.addEventListener("focusin", onSymbolOver);
  document.addEventListener("focusout", onSymbolOut);

  document.addEventListener("DOMContentLoaded", function () {
    wireDisclosures(document);
    var source = document.getElementById("agnesse-events");
    if (source && source.textContent.trim()) {
      source.textContent.split("\n").forEach(function (line) {
        if (line.trim()) apply(JSON.parse(line));
      });
    }
    var hide = document.getElementById("hidePassedTests");
    if (hide) {
      hide.addEventListener("change", applyHidePassed);
    }
  });

  window.AgNesseResults = { shouldOpen: shouldOpen, apply: apply, renderEvents: renderEvents };
})();
