package agnesse.fixtures;

import agnesse.html.HtmlUtil;
import agnesse.testsystems.slim.ResultHtml;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The HTML a person sees for the last test response: the tables, the drawn
 * values, the failing cells, and the notes. {@code show} leaves this in the
 * outer page.
 */
public class ResultView {

  public String renderedResult() throws Exception {
    String sent = AgNesseFixtureContext.sender == null ? "" : AgNesseFixtureContext.sender.sentData();
    return html(sent);
  }

  public boolean renderedResultContains(String text) throws Exception {
    return text != null && renderedResult().contains(text);
  }

  static String html(String sent) {
    StringBuilder body = new StringBuilder();
    String text = JsonBody.parse(sent).text();
    if (text != null) {
      write(body, text.trim());
    }
    return "<div class=\"rendered-test\">" + body + "</div>";
  }

  private static void write(StringBuilder html, String text) {
    if (!text.contains("\n") && text.startsWith("{")) {
      writeOne(html, new JSONObject(text));
      return;
    }
    for (String line : text.split("\n")) {
      if (!line.isBlank()) {
        writeOne(html, new JSONObject(line));
      }
    }
  }

  private static void writeOne(StringBuilder html, JSONObject object) {
    if (object.has("run")) {
      writeRun(html, object.getJSONObject("run"));
      return;
    }
    if (!"table-done".equals(object.optString("event")) && !"output".equals(object.optString("event"))) {
      return;
    }
    if ("output".equals(object.optString("event"))) {
      html.append("<p class=\"error\">").append(escape(object.optString("text"))).append("</p>");
      return;
    }
    html.append(ResultHtml.block(object.getJSONObject("block")));
  }

  private static void writeRun(StringBuilder html, JSONObject run) {
    JSONArray pages = run.optJSONArray("pages");
    if (pages == null) {
      return;
    }
    for (int page = 0; page < pages.length(); page++) {
      JSONArray blocks = pages.getJSONObject(page).optJSONArray("blocks");
      if (blocks == null) {
        continue;
      }
      for (int block = 0; block < blocks.length(); block++) {
        html.append(ResultHtml.block(blocks.getJSONObject(block)));
      }
    }
  }

  private static String escape(String text) {
    return HtmlUtil.escapeHTML(text);
  }
}
