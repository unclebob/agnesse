package agnesse.junit;

import agnesse.ContextConfigurator;
import agnesse.AgNesseContext;
import agnesse.testrunner.MultipleTestsRunner;
import agnesse.testrunner.SuiteContentsFinder;
import agnesse.testrunner.run.TestRun;
import agnesse.testsystems.ConsoleExecutionLogListener;
import agnesse.testsystems.TestSummary;
import agnesse.testsystems.TestSystemListener;
import agnesse.wiki.WikiPage;

import java.io.File;
import java.text.MessageFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class JUnitHelper {

  public static final String PAGE_TYPE_SUITE="suite";
  public static final String PAGE_TYPE_TEST="test";
  private final String outputDir;
  private final String agNesseRootPath;
  private final TestSystemListener resultsListener;
  private int port = 0;
  private boolean debugMode = true;

  public JUnitHelper(String agNesseRootPath, String outputPath) {
    this(agNesseRootPath, outputPath, new PrintTestListener());
  }

  public JUnitHelper(String agNesseDir, String outputDir,
                     TestSystemListener resultsListener) {
    this.agNesseRootPath = agNesseDir;
    this.outputDir = outputDir;
    this.resultsListener = resultsListener;
  }

  public void setPort(int port) {
    this.port = port;
  }

  public void setDebugMode(boolean enabled) {
    debugMode = enabled;
  }

  public void assertTestPasses(String testName) throws Exception {
    assertPasses(testName, PAGE_TYPE_TEST, null);
  }

  public void assertSuitePasses(String suiteName) throws Exception {
    assertPasses(suiteName, PAGE_TYPE_SUITE, null);
  }

  public void assertSuitePasses(String suiteName, String suiteFilter) throws Exception {
    assertPasses(suiteName, PAGE_TYPE_SUITE, suiteFilter);
  }

  public void assertSuitePasses(String suiteName, String suiteFilter, String excludeSuiteFilter) throws Exception {
    assertPasses(suiteName, PAGE_TYPE_SUITE, suiteFilter, excludeSuiteFilter);
  }

  public void assertPasses(String pageName, String pageType, String suiteFilter) throws Exception {
    assertPasses(pageName, pageType, suiteFilter, null);
  }

  public void assertPasses(String pageName, String pageType, String suiteFilter, String excludeSuiteFilter) throws Exception {
    AgNesseContext context = ContextConfigurator
      .systemDefaults()
      .withRootPath(agNesseRootPath)
      .withPort(port)
      .makeAgNesseContext();

    agnesse.results.JsonResultsFormatter results = new agnesse.results.JsonResultsFormatter(new StringBuilder(), false, null);
    results.setSuiteName(pageName);
    List<WikiPage> pages = initChildren(pageName, suiteFilter, excludeSuiteFilter, context);
    TestRun run = createTestRun(context, suiteRoot(pageName, context), pages);
    MultipleTestsRunner testRunner = createTestRunner(run, context, debugMode);
    testRunner.addTestSystemListener(results);
    testRunner.addTestSystemListener(resultsListener);
    testRunner.addExecutionLogListener(results);
    testRunner.addExecutionLogListener(new ConsoleExecutionLogListener());

    testRunner.executeTestPages();
    results.finish();
    agnesse.results.JunitXmlWriter.write(results.document(), new File(outputDir, pageName + ".xml").toPath());
    TestSummary summary = agnesse.results.RunDocument.countsOf(
      results.document().getJSONObject("run").getJSONObject("counts"));

    assertEquals("wrong", 0, summary.getWrong());
    assertEquals("exceptions", 0, summary.getExceptions());
    assertTrue(msgAtLeastOneTest(pageName, summary), summary.getRight() > 0);
  }

  private List<WikiPage> initChildren(String suiteName, String suiteFilter, String excludeSuiteFilter, AgNesseContext context) {
    WikiPage suiteRoot = getSuiteRootPage(suiteName, context, Collections.emptyMap());
    if (!suiteRoot.getData().hasAttribute("Suite")) {
      return Arrays.asList(suiteRoot);
    }
    return new SuiteContentsFinder(suiteRoot, new agnesse.testrunner.SuiteFilter(suiteFilter, excludeSuiteFilter), context.getRootPage()).getAllPagesToRunForThisSuite();
  }

  static WikiPage getSuiteRootPage(String suiteName, AgNesseContext context, Map<String, String> customProperties) {
    return context.getPage(suiteName, customProperties);
  }

  static MultipleTestsRunner createTestRunner(TestRun run, AgNesseContext context, boolean debugMode) {
    MultipleTestsRunner runner = new MultipleTestsRunner(run, context.testSystemFactory);
    runner.setRunInProcess(debugMode);
    return runner;
  }

  static TestRun createTestRun(AgNesseContext context, List<WikiPage> pages) {
    return context.testRunFactoryRegistry.createRun(pages);
  }

  static TestRun createTestRun(AgNesseContext context, WikiPage suite, List<WikiPage> pages) {
    return context.testRunFactoryRegistry.createRun(suite, pages);
  }

  private static WikiPage suiteRoot(String pageName, AgNesseContext context) {
    return getSuiteRootPage(pageName, context, Collections.emptyMap());
  }

  static String msgAtLeastOneTest(String pageName, TestSummary summary) {
    return MessageFormat.format("at least one test executed in {0}\n{1}",
      pageName, summary.toString());
  }
}
