package agnesse.testsystems.slim;

import agnesse.html.HtmlUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Set;

/** HTML for one result block, built only from its JSON. */
public final class ResultHtml {
  private static final Set<String> STATUSES = Set.of("pass", "fail", "error", "ignore", "symbol");

  private ResultHtml() {
  }

  public static String block(JSONObject block) {
    StringBuilder html = new StringBuilder();
    html.append("<table class=\"agnesse-table");
    String name = block.optString("name", "");
    if (!name.isEmpty()) {
      html.append(' ').append(HtmlUtil.escapeHTML(name));
    }
    html.append("\">\n");
    JSONArray rows = block.optJSONArray("rows");
    if (rows != null) {
      for (int i = 0; i < rows.length(); i++) {
        html.append(row(rows.getJSONObject(i)));
      }
    }
    html.append("</table>\n");
    return html.toString();
  }

  private static String row(JSONObject row) {
    JSONArray cells = row.optJSONArray("cells");
    String rendered = cellsHtml(cells);
    if (row.isNull("scenario")) {
      return "<tr>" + rendered + "</tr>\n";
    }
    int span = cells == null ? 1 : Math.max(1, cells.length());
    return "<tr><td colspan=\"" + span + "\">" + scenario(row.getJSONObject("scenario"), rendered) + "</td></tr>\n";
  }

  private static String cellsHtml(JSONArray cells) {
    StringBuilder html = new StringBuilder();
    if (cells != null) {
      for (int column = 0; column < cells.length(); column++) {
        html.append(cell(cells.getJSONObject(column)));
      }
    }
    return html.toString();
  }

  private static String scenario(JSONObject scenario, String cells) {
    String status = text(scenario, "status");
    String cls = status.isEmpty() ? "scenario-call" : "scenario-call " + status;
    StringBuilder body = new StringBuilder();
    JSONArray blocks = scenario.optJSONArray("blocks");
    if (blocks != null) {
      for (int i = 0; i < blocks.length(); i++) {
        body.append(block(blocks.getJSONObject(i)));
      }
    }
    return "<details class=\"" + cls + "\"><summary><button type=\"button\" class=\"scenario-toggle\" aria-expanded=\"false\">"
      + "<span class=\"when-closed\">▸</span><span class=\"when-open\">▾</span></button>"
      + "<table class=\"agnesse-table scenario-line\"><tr>" + cells + "</tr></table></summary><div class=\"scenario-body\">"
      + body + "</div></details>";
  }

  public static String cell(JSONObject cell) {
    String status = status(cell);
    String cls = status.isEmpty() ? "" : " class=\"" + status + "\"";
    return "<td" + cls + ">" + inner(cell) + "</td>";
  }

  /** The words inside one cell: original text, a comparison, and an error. */
  public static String inner(JSONObject cell) {
    String compared = compared(cell);
    String body = compared.isEmpty() ? HtmlUtil.escapeHTML(words(cell)) : compared;
    String message = errorMessage(cell);
    if (message.isEmpty()) {
      return body;
    }
    if (body.isEmpty()) {
      return HtmlUtil.escapeHTML(message);
    }
    return body + " " + HtmlUtil.escapeHTML(message);
  }

  private static String status(JSONObject cell) {
    String status = text(cell, "status");
    if (status.isEmpty() && hasError(cell)) {
      status = "error";
    }
    return STATUSES.contains(status) ? status : "";
  }

  private static String words(JSONObject cell) {
    String symbol = text(cell, "symbol");
    if (!symbol.isEmpty()) {
      return symbolText(symbol, text(cell, "value"));
    }
    String value = text(cell, "value");
    if (!value.isEmpty()) {
      return value;
    }
    String actual = text(cell, "actual");
    String expected = text(cell, "expected");
    if ("ignore".equals(status(cell)) && !expected.isEmpty() && !actual.isEmpty() && !actual.equals(expected)) {
      return expected + " " + actual;
    }
    if (!actual.isEmpty()) {
      return actual;
    }
    return expected;
  }

  /** A failed comparison shows the actual beside the expected. */
  private static String compared(JSONObject cell) {
    String status = status(cell);
    if (!"fail".equals(status) && !"error".equals(status)) {
      return "";
    }
    String expected = text(cell, "expected");
    String actual = text(cell, "actual");
    if (expected.isEmpty() || actual.isEmpty() || expected.equals(actual)) {
      return "";
    }
    return "<span class=\"" + status + "\">[" + HtmlUtil.escapeHTML(actual) + "] expected ["
      + HtmlUtil.escapeHTML(expected) + "]</span>";
  }

  private static String errorMessage(JSONObject cell) {
    if (!hasError(cell)) {
      return "";
    }
    return text(cell.getJSONObject("error"), "message");
  }

  private static boolean hasError(JSONObject cell) {
    return !cell.isNull("error") && cell.get("error") instanceof JSONObject;
  }

  private static String symbolText(String symbol, String value) {
    boolean secret = symbol.startsWith("SECRET_");
    String shown = secret ? "*****" : value;
    String arrow = secret ? "->" : "<-";
    return "$" + symbol + arrow + "[" + shown + "]";
  }

  private static String text(JSONObject cell, String name) {
    if (cell.isNull(name)) {
      return "";
    }
    return String.valueOf(cell.get(name));
  }
}
