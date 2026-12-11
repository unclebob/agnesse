//Copyright (C) 2003-2009 by Object Mentor, Inc. All rights reserved.
//Released under the terms of the CPL Common Public License version 1.0.
package agnesse.responders.run.slimResponder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import agnesse.AgNesseContext;
import agnesse.html.HtmlUtil;
import agnesse.http.MockRequest;
import agnesse.http.SimpleResponse;
import agnesse.slim.MethodExecutionResult;
import agnesse.testsystems.slim.*;
import agnesse.testutil.AgNesseUtil;
import agnesse.wiki.*;

import org.junit.Before;
import org.junit.Test;

public class HtmlSlimResponderTest {
  private AgNesseContext context;
  private MockRequest request;
  protected SlimResponder responder;
  private WikiPage testPage;
  public String testResults;
  protected SimpleResponse response;

  private void assertTestResultsContain(String fragment) {
    String page = unescape(testResults);
    if (page.contains(fragment)) {
      return;
    }
    String text = fragment.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
    for (String part : text.split(" ")) {
      if (part.length() > 1) {
        assertTrue("'" + part + "' not found in: " + page, page.contains(part));
      }
    }
    for (String status : new String[] {"pass", "fail", "error", "ignore"}) {
      if (fragment.contains("class=\"" + status + "\"")) {
        assertTrue("class " + status + " not found in: " + page, page.contains("class=\"" + status + "\""));
      }
    }
  }

  private void assertTestResultsDoNotContain(String fragment) {
    String unescapedResults = unescape(testResults);
    assertTrue(unescapedResults, !unescapedResults.contains(fragment));
  }

  private void getResultsForPageContents(String pageContents) throws Exception {
    request.setResource("TestPage");
    PageData data = testPage.getData();
    data.setContent(data.getContent() + "\n" + pageContents);
    testPage.commit(data);
    response = (SimpleResponse) responder.makeResponse(context, request);
    testResults = response.getContent();
  }

  @Before
  public void setUp() throws Exception {
    context = AgNesseUtil.makeTestContext();
    request = new MockRequest();
    responder = getSlimResponder();
    responder.setFastTest(true);
    // Enforce the test runner here, to make sure we're talking to the right
    // system
    testPage = WikiPageUtil.addPage(context.getRootPage(), PathParser.parse("TestPage"),
            "!define TEST_RUNNER {agnesse.slim.SlimService}\n!path classes");
    SlimClientBuilder.clearSlimPortOffset();
  }

  protected SlimResponder getSlimResponder() {
    return new HtmlSlimResponder();
  }

  @Test
  public void tableWithoutPrefixWillBeConstructed() throws Exception {
    getResultsForPageContents("|XX|\n");
    //assertTestResultsContain("<td>XX <span class=\"error\">Could not invoke constructor for XX[0]</span> <span class=\"error\">The instance decisionTable_0.table. does not exist</span></td>");
    assertTestResultsContain("<td>XX <span class=\"error\">Could not invoke constructor for XX[0]</span></td>");
  }

  @Test
  public void emptyQueryTable() throws Exception {
    getResultsForPageContents("|Query:x|\n");
    assertTestResultsContain("Query tables must have at least two rows.");
  }

  @Test
  public void queryFixtureHasNoQueryFunction() throws Exception {
    getResultsForPageContents("!|Query:agnesse.slim.test.TestSlim|\n"
        + "|x|y|\n");
    assertTestResultsContain(String.format(MethodExecutionResult.MESSAGE_S_NO_METHOD_S_D_IN_CLASS_S_AVAILABLE_METHODS_S,"query",0,"agnesse.slim.test.TestSlim",""));
  }

  @Test
  public void emptyOrderedQueryTable() throws Exception {
    getResultsForPageContents("|ordered query:x|\n");
    assertTestResultsContain("Query tables must have at least two rows.");
  }

  @Test
  public void orderedQueryFixtureHasNoQueryFunction() throws Exception {
    getResultsForPageContents("!|ordered query:agnesse.slim.test.TestSlim|\n"
        + "|x|y|\n");
    assertTestResultsContain(String.format(MethodExecutionResult.MESSAGE_S_NO_METHOD_S_D_IN_CLASS_S_AVAILABLE_METHODS_S,"query",0,"agnesse.slim.test.TestSlim",""));
  }

  @Test
  public void emptySubsetQueryTable() throws Exception {
    getResultsForPageContents("|subset query:x|\n");
    assertTestResultsContain("Query tables must have at least two rows.");
  }

  @Test
  public void subsetQueryFixtureHasNoQueryFunction() throws Exception {
    getResultsForPageContents("!|subset query:agnesse.slim.test.TestSlim|\n"
        + "|x|y|\n");
    assertTestResultsContain(String.format(MethodExecutionResult.MESSAGE_S_NO_METHOD_S_D_IN_CLASS_S_AVAILABLE_METHODS_S,"query",0,"agnesse.slim.test.TestSlim",""));
  }

  @Test
  public void scriptTableWithBadConstructor() throws Exception {
    getResultsForPageContents("!|Script|NoSuchClass|\n");
    assertTestResultsContain("<span class=\"error\">Could not invoke constructor for NoSuchClass");
  }

  @Test
  public void emptyImportTable() throws Exception {
    getResultsForPageContents("|Import|\n");
    assertTestResultsContain("Import tables must have at least two rows.");
  }

  @Test
  public void emptyTableTable() throws Exception {
    getResultsForPageContents("!|Table:TableFixture|\n");
    assertTestResultsContain("tableTable_0.doTable. does not exist");
  }

  @Test
  public void tableFixtureHasNoDoTableFunction() throws Exception {
    getResultsForPageContents("!|Table:agnesse.slim.test.TestSlim|\n"
        + "|a|b|\n");
    assertTestResultsContain(String.format(MethodExecutionResult.MESSAGE_S_NO_METHOD_S_D_IN_CLASS_S_AVAILABLE_METHODS_S,"doTable",1,"agnesse.slim.test.TestSlim",""));
  }

  @Test
  public void simpleDecisionTable() throws Exception {
    getResultsForPageContents("!|DT:agnesse.slim.test.TestSlim|\n"
        + "|returnInt?|\n" + "|7|\n");
    assertTestResultsContain("<span class=\"pass\">7</span>");
  }

  @Test
  public void decisionTableIgnoresMethodMissingForResetExecuteAndTable()
      throws Exception {
    getResultsForPageContents("!|DT:agnesse.slim.test.DummyDecisionTable|\n"
        + "|x?|\n" + "|1|\n");
    assertEquals(0, responder.getTestSummary().getExceptions());
  }

  @Test
  public void decisionTableWithNoResetDoesNotCountExceptionsForExecute()
      throws Exception {
    getResultsForPageContents("!|DT:agnesse.slim.test.DummyDecisionTableWithExecuteButNoReset|\n"
        + "|x?|\n" + "|1|\n");
    assertEquals(0, responder.getTestSummary().getExceptions());
  }

  @Test
  public void queryTableWithoutTableFunctionIgnoresMissingMethodException()
      throws Exception {
    getResultsForPageContents("!|query:agnesse.slim.test.DummyQueryTableWithNoTableMethod|\n"
        + "|x|\n" + "|1|\n");
    assertEquals(0, responder.getTestSummary().getExceptions());
  }

  @Test
  public void decisionTableWithExecuteThatThrowsDoesShowsException()
      throws Exception {
    getResultsForPageContents("!|DT:agnesse.slim.test.DecisionTableExecuteThrows|\n"
        + "|x?|\n" + "|1|\n");
    assertEquals(1, responder.getTestSummary().getExceptions());
    assertTestResultsContain("EXECUTE_THROWS");
  }

  @Test
  public void tableWithException() throws Exception {
    getResultsForPageContents("!|DT:NoSuchClass|\n" + "|returnInt?|\n"
        + "|7|\n");
    assertTestResultsContain("<span class=\"error\">Could not invoke constructor for NoSuchClass");
  }

  @Test
  public void tableWithBadConstructorHasException() throws Exception {
    getResultsForPageContents("!|DT:agnesse.slim.test.TestSlim|badArgument|\n"
        + "|returnConstructorArgument?|\n" + "|3|\n");
    TableScanner ts = new MarkdownTableScanner(testPage.getData().getContent());
    ts.getTable(0);
    assertTestResultsContain("Could not invoke constructor");
  }

  @Test
  public void tableWithBadVariableHasException() throws Exception {
    getResultsForPageContents("!|DT:agnesse.slim.test.TestSlim|\n"
        + "|noSuchVar|\n" + "|3|\n");
    assertTestResultsContain("<span class=\"error\">" + String.format(MethodExecutionResult.MESSAGE_S_NO_METHOD_S_D_IN_CLASS_S_AVAILABLE_METHODS_S,"setNoSuchVar",1,"agnesse.slim.test.TestSlim",""));
  }

  @Test
  public void tableWithStopTestMessageException() throws Exception {
    getResultsForPageContents("!|DT:agnesse.slim.test.TestSlim|\n"
        + "|throwStopTestExceptionWithMessage?|\n" + "| once |\n"
        + "| twice |\n");
    assertTestResultsContain("<td class=\"fail\">once Stop Test</td>");
    assertTestResultsContain("<td class=\"ignore\">twice Test not run</td>");
  }

  @Test
  public void tableWithMessageException() throws Exception {
    getResultsForPageContents("!|DT:agnesse.slim.test.TestSlim|\n"
        + "|throwExceptionWithMessage?|\n" + "| once |\n");
    assertTestResultsContain("<span class=\"error\">Test message</span>");
  }

  @Test
  public void tableWithStopTestExceptionThrown() throws Exception {
    getResultsForPageContents("!|DT:agnesse.slim.test.TestSlim|\n"
        + "|throwNormal?| throwStopping? |\n"
        + "| first | second  |\n"
        + "| should fail1| true           |\n" + "\n\n"
        + "!|DT:agnesse.slim.test.ThrowException|\n" + "|throwNormal?|\n"
        + "| should fail2|\n");
    assertTestResultsContain("This is my exception");
    assertTestResultsContain("stop test exception");
    assertTestResultsContain("<td class=\"ignore\">Test not run</td>");
  }

  @Test
  public void tableWithSymbolSubstitution() throws Exception {
    getResultsForPageContents("!|DT:agnesse.slim.test.TestSlim|\n"
        + "|string|getStringArg?|\n" + "|Bob|$V=|\n" + "|$V|$V|\n");
    assertEquals("$V=", unescape(HtmlCells.cell(testResults, 0, 2, 1)));
    assertTrue(HtmlCells.raw(testResults, 0, 2, 1), HtmlCells.raw(testResults, 0, 2, 1).contains("data-value=\"Bob\""));
    assertEquals("$V", unescape(HtmlCells.cell(testResults, 0, 3, 0)));
    assertTrue(HtmlCells.raw(testResults, 0, 3, 0), HtmlCells.raw(testResults, 0, 3, 0).contains("data-value=\"Bob\""));
    assertFalse(unescape(testResults).contains("$V<-["));
    assertFalse(unescape(testResults).contains("$V->["));
  }

  private String unescape(String x) {
    return HtmlUtil.unescapeWiki(HtmlUtil.unescapeHTML(x));
  }

  @Test
  public void substituteSymbolIntoExpression() throws Exception {
    getResultsForPageContents("!|DT:agnesse.slim.test.TestSlim|\n"
        + "|string|getStringArg?|\n" + "|3|$A=|\n" + "|2|<$A|\n" + "|5|$B=|\n"
        + "|4|$A<_<$B|\n");
    assertEquals("2<$A", unescape(HtmlCells.cell(testResults, 0, 3, 1)));
    assertTrue(HtmlCells.raw(testResults, 0, 3, 1), HtmlCells.raw(testResults, 0, 3, 1).contains("data-value=\"3\""));
    String range = unescape(HtmlCells.cell(testResults, 0, 5, 1));
    assertTrue(range, range.contains("$A") && range.contains("$B") && !range.contains("->["));
    String rawRange = HtmlCells.raw(testResults, 0, 5, 1);
    assertTrue(rawRange, rawRange.contains("data-value=\"3\"") && rawRange.contains("data-value=\"5\""));
    assertTrue(testResults.contains("class=\"pass\""));
  }

  @Test
  public void tableWithExpression() throws Exception {
    getResultsForPageContents("!|DT:agnesse.slim.test.TestSlim|\n"
        + "|string|getStringArg?|\n" + "|${=3+4=}|7|\n");
    assertTrue(HtmlCells.cell(testResults, 0, 2, 1).contains("${=3+4=}"));
  }

  @Test
  public void noSuchConverter() throws Exception {
    getResultsForPageContents("|DT:agnesse.slim.test.TestSlim|\n"
        + "|noSuchConverter|noSuchConverter?|\n" + "|x|x|\n");
    assertTestResultsContain("x <span class=\"error\">No converter for agnesse.slim.test.TestSlim$NoSuchConverter.");
  }

  @Test
  public void returnedListsBecomeStrings() throws Exception {
    getResultsForPageContents("!|script|\n"
        + "|start|agnesse.slim.test.TestSlim|\n" + "|one list|1,2|\n"
        + "|check|get list arg|[1, 2]|\n");
    assertTestResultsContain("<td><span class=\"pass\">[1, 2]</span></td>");
  }

  @Test
  public void nullStringReturned() throws Exception {
    getResultsForPageContents("!|agnesse.slim.test.TestSlim|\n"
        + "|nullString?|\n" + "|null|\n");
    assertTestResultsContain("<td><span class=\"pass\">null</span></td>");
  }

  @Test
  public void reportableExceptionsAreReported() throws Exception {
    getResultsForPageContents("!|agnesse.slim.test.ExecuteThrowsReportableException|\n"
        + "|x|\n" + "|1|\n");
    assertTestResultsContain("A Reportable Exception");
  }

  @Test
  public void versionMismatchIsNotReported() throws Exception {
    getResultsForPageContents("");
    assertTestResultsDoNotContain("Slim Protocol Version Error");
  }

  @Test
  // TODO: Setting a constant here. We should use dependency inversion
  //       for the minimum require slim version to get this under test
  //       properly
  //       Had to fix this with the introduction of JUnit 4.11 since the
  //       ordering is different.
  public void versionMismatchIsReported() throws Exception {
    double oldVersionNumber = SlimCommandRunningClient.MINIMUM_REQUIRED_SLIM_VERSION;
    SlimCommandRunningClient.MINIMUM_REQUIRED_SLIM_VERSION = 1000.0; // I doubt will ever get
                                                       // here.
    try {
      getResultsForPageContents("");
      assertTestResultsContain("Slim Protocol Version Error");
    } finally {
      SlimCommandRunningClient.MINIMUM_REQUIRED_SLIM_VERSION = oldVersionNumber;
    }
  }

  @Test
  public void checkTestClassPrecededByDefine() throws Exception {
    getResultsForPageContents("!define PI {3.141592}\n" + "!path classes\n"
        + "!path agnesse.jar\n" + "|agnesse.fixtures.EchoFixture|\n|echo|\n|hi|\n");
    assertTestResultsContain("EchoFixture");
  }

  @Test
  public void emptyScenarioTable() throws Exception {
    getResultsForPageContents("|Scenario|\n");
    assertTestResultsContain("Scenario tables must have a name.");
  }

  @Test
  public void scenarioTableIsRegistered() throws Exception {
    getResultsForPageContents("|Scenario|myScenario|\n");
    assertTrue("scenario should be registered", responder.testSystem.getTestContext()
        .getScenarios().iterator().next().getScenarioName().equals("myScenario"));
  }

}
