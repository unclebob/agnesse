package agnesse.testsystems.slim;

import agnesse.results.BlockJson;
import agnesse.testrunner.WikiPageDescriptor;
import agnesse.testrunner.WikiTestPage;
import agnesse.testsystems.slim.results.SlimExceptionResult;
import agnesse.testsystems.slim.results.SlimTestResult;
import agnesse.testsystems.slim.tables.SlimTableFactory;
import agnesse.wiki.PathParser;
import agnesse.wiki.WikiPage;
import agnesse.wiki.WikiPageUtil;
import agnesse.wiki.fs.InMemoryPage;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * An error is written onto the result. The cells that were on the page stay
 * filled in, with the actual, the expected, or the exception beside them.
 */
public class ErrorCellsStayPopulatedTest {

  @Test
  public void aRowExceptionLeavesTheLaterRowAddressable() {
    MarkdownTable table = MarkdownTable.parse("""
      | decision:X | |
      | --- | --- |
      | x | x? |
      | 5 | 5 |
      | 2 | 2 |
      """);
    table.updateContent(-1, 2, new SlimExceptionResult("k", "message:<<EXECUTE_THROWS>>"));
    table.updateContent(1, 3, SlimTestResult.fail("0", "2"));

    assertEquals("2", table.originalCell(0, 3));
    assertEquals("2", table.originalCell(1, 3));
    String html = ResultHtml.block(BlockJson.from(table));
    assertTrue(html, html.contains("EXECUTE_THROWS"));
    assertTrue(html, html.contains(">5<"));
    assertTrue(html, cell(html, 3, 0).contains("2"));
    assertTrue(html, cell(html, 3, 1).contains("2"));
    assertTrue(html, cell(html, 3, 1).contains("0"));
    assertFalse(html, html.contains("<td></td>"));
    assertFalse(html, html.contains("<td class=\"error\"></td>"));
  }

  @Test
  public void anIgnoredCellKeepsTheWordsThatWereWritten() {
    JSONObject cell = new JSONObject()
      .put("status", "ignore")
      .put("actual", "Test not run")
      .put("expected", "should fail1")
      .put("value", JSONObject.NULL)
      .put("symbol", JSONObject.NULL)
      .put("error", JSONObject.NULL);
    JSONObject block = new JSONObject()
      .put("name", "decision")
      .put("rows", new org.json.JSONArray().put(new JSONObject()
        .put("cells", new org.json.JSONArray().put(cell))));

    String html = ResultHtml.block(block);

    assertTrue(html, html.contains("should fail1"));
    assertTrue(html, html.contains("Test not run"));
    assertTrue(html, html.contains("class=\"ignore\""));
  }

  @Test
  public void anExceptionCellKeepsItsWordsBesideTheMessage() throws Exception {
    String html = page("""
      | script | agnesse.slim.test.TestSlim | |
      | --- | --- | --- |
      | check | echo string | hi | hi |
      | check | no such method | x | true |
      | check | throw normal | true |
      """);

    assertTrue(html, html.contains("echo string"));
    assertTrue(html, html.contains(">hi<") || html.contains(">hi "));
    assertTrue(html, html.contains("no such method"));
    assertTrue(html, html.contains(">x<") || html.contains(">x "));
    assertTrue(html, html.contains("true"));
    assertTrue(html, html.contains("throw normal"));
    assertTrue(html, html.contains("This is my exception"));
    assertTrue(html, html.contains("class=\"error\""));
    assertFalse(html, html.contains("<td></td>"));
    assertFalse(html, html.contains("<td class=\"error\"></td>"));
  }

  @Test
  public void decisionQueryAndScenarioErrorsKeepTheWrittenCells() throws Exception {
    String decision = page("""
      | decision:agnesse.slim.test.DecisionTableExecuteThrows | |
      | --- | --- |
      | x | x? |
      | 5 | 5 |
      | 2 | 2 |
      """);
    assertTrue(decision, decision.contains("EXECUTE_THROWS"));
    assertTrue(decision, decision.contains(">5<"));
    assertTrue(decision, decision.contains(">2<"));
    assertTrue(decision, decision.contains("x?"));

    String missing = page("""
      | decision:NoSuchClass |
      | --- |
      | returnInt? |
      | 7 |
      """);
    assertTrue(missing, missing.contains("returnInt?"));
    assertTrue(missing, missing.contains(">7 "));
    assertTrue(missing, missing.contains("does not exist"));
    assertTrue(missing, missing.contains("class=\"error\""));

    String query = page("""
      | query:agnesse.slim.test.TestSlim |
      | --- | --- |
      | n | 2n |
      | 1 | 2 |
      """);
    assertTrue(query, query.contains(">n<"));
    assertTrue(query, query.contains("2n"));
    assertTrue(query, query.contains(">1<"));
    assertTrue(query, query.contains(">2<"));
    assertTrue(query, query.contains("class=\"error\""));

    String scenario = page("""
      | scenario | blow word | word | |
      | --- | --- | --- | --- |
      | check | throw normal | true |

      | script | agnesse.slim.test.TestSlim |
      | --- | --- |
      | blow word | hi |
      """);
    assertTrue(scenario, scenario.contains("blow word"));
    assertTrue(scenario, scenario.contains(">hi<"));
    assertTrue(scenario, scenario.contains("throw normal"));
    assertTrue(scenario, scenario.contains("true"));
    assertTrue(scenario, scenario.contains("This is my exception"));
  }

  @Test
  public void aStopLeavesTheSkippedWordsInTheCell() throws Exception {
    String html = page("""
      | script | agnesse.slim.test.TestSlim | |
      | --- | --- | --- |
      | check | throw stopping | reached |
      | check | echo string | later | kept |
      """);
    assertTrue(html, html.contains("throw stopping"));
    assertTrue(html, html.contains("reached"));
    assertTrue(html, html.contains("echo string"));
    assertTrue(html, html.contains("later"));
    assertTrue(html, html.contains("kept"));
    assertTrue(html, html.contains("Test not run") || html.contains("stop test"));
  }

  private static String cell(String html, int row, int column) {
    return HtmlCells.cell(html, 0, row, column);
  }

  private static String page(String markdown) throws Exception {
    WikiPage root = InMemoryPage.makeRoot("RooT");
    WikiPage wiki = WikiPageUtil.addPage(root, PathParser.parse("Example"), markdown);
    SlimClient client = new InProcessSlimClientBuilder(
      new WikiPageDescriptor(wiki, true, false), ErrorCellsStayPopulatedTest.class.getClassLoader()).build();
    HtmlSlimTestSystem system = new HtmlSlimTestSystem("slim", client, new SlimTableFactory());
    system.start();
    try {
      system.runTests(new WikiTestPage(wiki));
    } finally {
      system.bye();
    }
    StringBuilder html = new StringBuilder();
    for (MarkdownTable table : system.executedPage().getTableScanner()) {
      html.append(ResultHtml.block(BlockJson.from(table)));
    }
    return html.toString();
  }
}
