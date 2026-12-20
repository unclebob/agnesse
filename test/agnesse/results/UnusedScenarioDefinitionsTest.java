package agnesse.results;

import agnesse.testrunner.WikiPageDescriptor;
import agnesse.testrunner.WikiTestPage;
import agnesse.testsystems.slim.HtmlSlimTestSystem;
import agnesse.testsystems.slim.InProcessSlimClientBuilder;
import agnesse.testsystems.slim.tables.SlimTableFactory;
import agnesse.wiki.PageData;
import agnesse.wiki.PathParser;
import agnesse.wiki.WikiPage;
import agnesse.wiki.WikiPageUtil;
import agnesse.wiki.fs.InMemoryPage;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class UnusedScenarioDefinitionsTest {

  @Test
  public void unusedLibraryScenariosStayOutOfThePageResult() throws Exception {
    WikiPage root = InMemoryPage.makeRoot("RooT");
    WikiPageUtil.addPage(root, PathParser.parse("ScenarioLibrary"), """
      { "type": "test-adjunct" }
      | scenario | unused greeting |
      | --- | --- |
      | note | library-only-step |

      | scenario | used greeting |
      | --- | --- |
      | note | library-used-step |
      """);
    WikiPage page = WikiPageUtil.addPage(root, PathParser.parse("Calls"), """
      { "type": "test" }
      | scenario | local greeting |
      | --- | --- |
      | note | page-only-step |

      | script |
      | --- |
      | used greeting |
      """);
    markTest(page);

    JsonResultsFormatter formatter = new JsonResultsFormatter(new StringBuilder(), false, null);
    HtmlSlimTestSystem system = start(page);
    system.addTestSystemListener(formatter);
    StringBuilder html = new StringBuilder();
    system.addTestSystemListener(new HtmlCapture(html));
    try {
      system.runTests(new WikiTestPage(page));
    } finally {
      system.bye();
    }
    formatter.finish();

    String json = formatter.document().toString();
    assertFalse(json, json.contains("library-only-step"));
    assertTrue(json, json.contains("page-only-step"));
    assertTrue(json, json.contains("library-used-step"));
    assertTrue(json, json.contains("used greeting"));

    String rendered = html.toString();
    assertFalse(rendered, rendered.contains("library-only-step"));
    assertTrue(rendered, rendered.contains("page-only-step"));
    assertTrue(rendered, rendered.contains("library-used-step"));
  }

  @Test
  public void aSetUpTableStillAppearsInTheResult() throws Exception {
    WikiPage root = InMemoryPage.makeRoot("RooT");
    WikiPageUtil.addPage(root, PathParser.parse("SetUp"), """
      { "type": "test-adjunct" }
      | script | agnesse.slim.test.TestSlim |
      | --- | --- |
      | note | setup-step |
      """);
    WikiPage page = WikiPageUtil.addPage(root, PathParser.parse("Calls"), """
      { "type": "test" }
      | script | agnesse.slim.test.TestSlim |
      | --- | --- |
      | note | page-step |
      """);
    markTest(page);

    JsonResultsFormatter formatter = new JsonResultsFormatter(new StringBuilder(), false, null);
    HtmlSlimTestSystem system = start(page);
    system.addTestSystemListener(formatter);
    try {
      system.runTests(new WikiTestPage(page));
    } finally {
      system.bye();
    }
    formatter.finish();

    JSONArray blocks = formatter.document().getJSONObject("run").getJSONArray("pages").getJSONObject(0).getJSONArray("blocks");
    String json = blocks.toString();
    assertTrue(json, json.contains("setup-step"));
    assertTrue(json, json.contains("page-step"));
  }

  private static void markTest(WikiPage page) throws Exception {
    PageData data = page.getData();
    data.setAttribute("Test");
    page.commit(data);
  }

  private static HtmlSlimTestSystem start(WikiPage page) throws Exception {
    HtmlSlimTestSystem system = new HtmlSlimTestSystem("slim",
      new InProcessSlimClientBuilder(new WikiPageDescriptor(page, true, false),
        UnusedScenarioDefinitionsTest.class.getClassLoader()).build(),
      new SlimTableFactory());
    system.start();
    return system;
  }

  private static final class HtmlCapture implements agnesse.testsystems.TestSystemListener {
    private final StringBuilder html;

    private HtmlCapture(StringBuilder html) {
      this.html = html;
    }

    @Override public void testStarted(agnesse.testsystems.TestPage testPage) { }
    @Override public void testComplete(agnesse.testsystems.TestPage testPage, agnesse.testsystems.TestSummary testSummary) { }
    @Override public void testOutputChunk(agnesse.testsystems.TestPage testPage, String output) { html.append(output); }
    @Override public void testAssertionVerified(agnesse.testsystems.Assertion assertion, agnesse.testsystems.TestResult testResult) { }
    @Override public void testExceptionOccurred(agnesse.testsystems.Assertion assertion, agnesse.testsystems.ExceptionResult exceptionResult) { }
  }
}
