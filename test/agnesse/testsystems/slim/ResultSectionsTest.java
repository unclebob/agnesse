package agnesse.testsystems.slim;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ResultSectionsTest {
  @Test
  public void theDisclosureMarkerSitsBesideAPlainTitle() {
    String html = ResultSections.details("import", "<table></table>", false);
    assertTrue(html, html.contains("<button type=\"button\" class=\"disclosure\" aria-expanded=\"false\">&gt;</button>import"));
    assertTrue(html, html.contains("class=\"agnesse-section agnesse-include\""));
    assertFalse(html, html.contains("<a "));
    assertFalse(html, html.contains("<summary>import</summary>"));
  }

  @Test
  public void aPassingSectionStaysCollapsed() {
    String html = ResultSections.details("SetUp", "<table></table>", false);
    assertTrue(html.contains("<details class=\"agnesse-section agnesse-include\">"));
    assertFalse(html.contains(" open"));
    assertTrue(html.contains("<button type=\"button\" class=\"disclosure\" aria-expanded=\"false\">&gt;</button>SetUp"));
  }

  @Test
  public void aFailingSectionOpens() {
    assertTrue(ResultSections.shouldOpen(new JSONArray().put(block("fail", "no"))));
    String html = ResultSections.details("TearDown", "<td class=\"fail\">no</td>", true);
    assertTrue(html.contains("<details class=\"agnesse-section agnesse-include\" open>"));
  }

  @Test
  public void anErrorSectionOpens() {
    assertTrue(ResultSections.shouldOpen(new JSONArray().put(block("error", "missing"))));
  }

  @Test
  public void aSymbolCellShowsTheNameAndHoversTheValue() {
    String value = "{\"status\":\"rejected\"}";
    JSONObject symbol = new JSONObject()
      .put("status", "symbol")
      .put("symbol", "C1")
      .put("expected", "$C1=")
      .put("value", value)
      .put("actual", value);
    JSONObject mixed = new JSONObject().put("value", "prefix $A->[1] and $S->[<b>]");
    JSONObject plain = new JSONObject().put("value", "1 < 0");
    JSONObject block = new JSONObject().put("rows", new JSONArray().put(
      new JSONObject().put("cells", new JSONArray().put(symbol).put(mixed).put(plain))));

    String html = ResultHtml.block(block);

    assertTrue(symbol.getString("value").contains("rejected"));
    assertTrue(html, html.contains("<td class=\"symbol\"><span class=\"symbol\" tabindex=\"0\" data-value=\"{&quot;status&quot;:&quot;rejected&quot;}\">$C1=</span></td>"));
    assertTrue(html, html.contains("prefix <span class=\"symbol\" tabindex=\"0\" data-value=\"1\">$A</span> and <span class=\"symbol\" tabindex=\"0\" data-value=\"&lt;b&gt;\">$S</span>"));
    assertTrue(html, html.contains(">1 &lt; 0</td>"));
    assertFalse(html, html.contains("<-["));
    assertFalse(html, html.contains("->["));
    assertTrue(html, html.startsWith("<table class=\"agnesse-table\">"));

    JSONObject named = new JSONObject().put("name", "script").put("rows", new JSONArray());
    assertTrue(ResultHtml.block(named).contains("class=\"agnesse-table script\""));

    JSONObject kept = new JSONObject()
      .put("status", "pass")
      .put("actual", "no")
      .put("expected", "yes")
      .put("error", new JSONObject().put("message", "later"));
    JSONObject compared = new JSONObject().put("actual", "no").put("expected", "yes");
    String cells = ResultHtml.block(new JSONObject().put("rows", new JSONArray().put(
      new JSONObject().put("cells", new JSONArray().put(kept).put(compared)))));
    assertTrue(cells, cells.contains("<td class=\"pass\">"));
    assertTrue(cells, cells.contains(">no</td>"));
    assertFalse(cells, cells.contains("class=\"error\">no"));
  }

  @Test
  public void htmlUsesTheCellStatus() {
    String html = ResultHtml.block(block("pass", "exception"));
    assertTrue(html.contains("class=\"pass\""));
    assertTrue(html.contains(">exception<"));
    assertFalse(html.contains("class=\"fail\""));
    assertFalse(html.contains("class=\"error\""));
  }

  @Test
  public void aPassingSectionThatMentionsExceptionStaysClosed() {
    JSONObject block = block("pass", "this page explains an exception");
    assertFalse(ResultSections.shouldOpen(new JSONArray().put(block)));
    String html = ResultSections.details("SetUp", "this page explains an exception", false);
    assertFalse(html.contains(" open"));
  }

  @Test
  public void aMissingResultDoesNotOpen() {
    assertFalse(ResultSections.shouldOpen(null));
    assertFalse(ResultSections.shouldOpen(new JSONArray().put(new JSONObject().put("status", "pass"))));
    JSONObject row = new JSONObject();
    JSONObject block = new JSONObject().put("status", "pass").put("rows", new JSONArray().put(row));
    assertFalse(ResultSections.shouldOpen(new JSONArray().put(block)));
  }

  @Test
  public void aBlockStatusOpensEvenWhenItsCellsAreQuiet() {
    assertTrue(ResultSections.shouldOpen(new JSONArray().put(new JSONObject().put("status", "fail"))));
    assertTrue(ResultSections.shouldOpen(new JSONArray().put(new JSONObject().put("status", "error"))));
    assertTrue(ResultSections.shouldOpen(new JSONArray().put(new JSONObject().put("status", "table-failure"))));
  }

  @Test
  public void aNestedScenarioFailureOpensTheSection() {
    JSONObject child = new JSONObject().put("status", "fail").put("rows", new JSONArray());
    JSONObject scenario = new JSONObject().put("status", "fail").put("blocks", new JSONArray().put(child));
    JSONObject row = new JSONObject().put("cells", new JSONArray()).put("scenario", scenario);
    JSONObject block = new JSONObject().put("status", "pass").put("rows", new JSONArray().put(row));
    assertTrue(ResultSections.shouldOpen(new JSONArray().put(block)));
    JSONObject quiet = new JSONObject().put("status", JSONObject.NULL).put("blocks", new JSONArray());
    JSONObject plain = new JSONObject().put("cells", new JSONArray()).put("scenario", quiet);
    JSONObject calm = new JSONObject().put("status", "pass").put("rows", new JSONArray().put(plain));
    assertFalse(ResultSections.shouldOpen(new JSONArray().put(calm)));
  }

  @Test
  public void aPassingBlockOpensWhenACellFailedOrRecordedAnError() {
    assertTrue(ResultSections.shouldOpen(new JSONArray().put(passBlockWithCell("fail", null))));
    assertTrue(ResultSections.shouldOpen(new JSONArray().put(passBlockWithCell("error", null))));
    assertTrue(ResultSections.shouldOpen(new JSONArray().put(passBlockWithCell("pass", "boom"))));
  }

  private static JSONObject passBlockWithCell(String cellStatus, String error) {
    JSONObject cell = new JSONObject().put("status", cellStatus);
    if (error != null) {
      cell.put("error", error);
    }
    return new JSONObject()
      .put("status", "pass")
      .put("rows", new JSONArray().put(new JSONObject().put("cells", new JSONArray().put(cell))));
  }

  @Test
  public void setupAndIncludesAreSectionsAndTheTestPageIsNot() {
    assertEquals("SetUp", ResultSections.section("SetUp", "TestChild", "import"));
    assertEquals("Included", ResultSections.section("Included", "TestChild", "script"));
    assertEquals("import", ResultSections.section("TestChild", "TestChild", "import"));
    assertEquals("", ResultSections.section("TestChild", "TestChild", "script"));
  }

  private static JSONObject block(String status, String text) {
    JSONObject cell = new JSONObject()
      .put("row", 1)
      .put("column", 1)
      .put("status", status)
      .put("expected", text)
      .put("actual", JSONObject.NULL)
      .put("symbol", JSONObject.NULL)
      .put("value", JSONObject.NULL)
      .put("error", JSONObject.NULL);
    return new JSONObject()
      .put("name", "note")
      .put("status", status)
      .put("counts", new JSONObject().put("right", 1).put("wrong", 0).put("ignored", 0).put("exceptions", 0))
      .put("rows", new JSONArray().put(new JSONObject().put("cells", new JSONArray().put(cell))));
  }
}
