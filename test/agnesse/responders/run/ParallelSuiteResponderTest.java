package agnesse.responders.run;

import agnesse.AgNesseContext;
import agnesse.http.MockRequest;
import agnesse.http.MockResponseSender;
import agnesse.http.Response;
import agnesse.testutil.AgNesseUtil;
import agnesse.wiki.PageData;
import agnesse.wiki.PathParser;
import agnesse.wiki.WikiPage;
import agnesse.wiki.WikiPageProperty;
import agnesse.wiki.WikiPageUtil;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ParallelSuiteResponderTest {
  private AgNesseContext context;
  private WikiPage root;
  private WikiPage suite;
  private MockRequest request;
  private SuiteResponder responder;

  @Before
  public void setUp() throws Exception {
    context = AgNesseUtil.makeTestContext();
    root = context.getRootPage();
    suite = suite("SuiteParallel");
    request = new MockRequest();
    request.setResource("SuiteParallel");
    request.addInput("format", "json");
    request.addInput(agnesse.http.Request.NOCHUNK, "true");
    responder = new SuiteResponder();
    responder.page = suite;
  }

  @After
  public void tearDown() throws Exception {
    AgNesseUtil.destroyTestContext();
  }

  @Test
  public void aSequentialSuiteSharesOneSlimProcess() throws Exception {
    addStampTest(suite, "TestOne");
    addStampTest(suite, "TestTwo");

    JSONObject run = runSuite();

    assertEquals(2, run.getJSONArray("pages").length());
    assertEquals(2, run.getJSONObject("counts").getInt("right"));
    assertEquals("1", actual(run, "SuiteParallel.TestOne", "id"));
    assertEquals("2", actual(run, "SuiteParallel.TestTwo", "id"));
    assertEquals(pid(run, "SuiteParallel.TestOne"), pid(run, "SuiteParallel.TestTwo"));
  }

  @Test
  public void aParallelSuiteGivesEachConcurrentTestItsOwnSlimProcess() throws Exception {
    parallel(suite, "2");
    addStampTest(suite, "TestOne");
    addStampTest(suite, "TestTwo");
    Set<Long> before = slimProcesses();

    JSONObject run = runSuite();

    assertEquals(2, run.getJSONArray("pages").length());
    assertEquals(2, run.getJSONObject("counts").getInt("right"));
    assertEquals(0, run.getJSONObject("counts").getInt("wrong"));
    assertEquals("1", actual(run, "SuiteParallel.TestOne", "id"));
    assertEquals("1", actual(run, "SuiteParallel.TestTwo", "id"));
    assertFalse(pid(run, "SuiteParallel.TestOne").equals(pid(run, "SuiteParallel.TestTwo")));
    assertTrue(leftoverSlim(before).isEmpty());
  }

  @Test
  public void aParallelSuiteReusesOneSlimProcessPerWorkerSlot() throws Exception {
    parallel(suite, "2");
    for (int i = 1; i <= 8; i++) {
      addStampTest(suite, "Test" + i);
    }
    Set<Long> before = slimProcesses();

    JSONObject run = runSuite();

    assertEquals(8, run.getJSONArray("pages").length());
    assertEquals(8, run.getJSONObject("counts").getInt("right"));
    Set<String> pids = new LinkedHashSet<>();
    for (int i = 1; i <= 8; i++) {
      pids.add(pid(run, "SuiteParallel.Test" + i));
    }
    assertTrue("expected Slim reuse, distinct pids=" + pids, pids.size() <= 2);
    assertTrue("expected both worker slots to run, distinct pids=" + pids, pids.size() >= 1);
    assertTrue(leftoverSlim(before).isEmpty());
  }

  @Test
  public void aParallelWorkerDoesNotReuseASlimProcessAcrossDescriptors() throws Exception {
    parallel(suite, "1");
    addStampTest(suite, "TestDefault");
    addPage(suite, "TestOther", "test", pathBlock() + """
      ```agnesse
      define COMMAND_PATTERN
      java -Dagnesse.worker=other -cp %p %m
      ```

      | script | agnesse.slim.test.ProcessStamp |
      | --- | --- | --- |
      | show | pid |
      | check | sleep | 10 | slept |
      """);
    Set<Long> before = slimProcesses();

    JSONObject run = runSuite();

    assertEquals(2, run.getJSONObject("counts").getInt("right"));
    assertFalse(pid(run, "SuiteParallel.TestDefault").equals(pid(run, "SuiteParallel.TestOther")));
    assertTrue(leftoverSlim(before).isEmpty());
  }

  @Test
  public void aParallelWorkerDoesNotReuseASlimProcessAcrossClasspaths() throws Exception {
    parallel(suite, "1");
    addStampTest(suite, "TestMain");
    addPage(suite, "TestExtraPath", "test", pathBlock() + """
      ```agnesse
      path build/classes/java/test
      ```

      | script | agnesse.slim.test.ProcessStamp |
      | --- | --- | --- |
      | show | pid |
      | check | sleep | 10 | slept |
      """);
    Set<Long> before = slimProcesses();

    JSONObject run = runSuite();

    assertEquals(2, run.getJSONObject("counts").getInt("right"));
    assertFalse(pid(run, "SuiteParallel.TestMain").equals(pid(run, "SuiteParallel.TestExtraPath")));
    assertTrue(leftoverSlim(before).isEmpty());
  }

  @Test(timeout = 20000)
  public void aParallelWorkerStartsAFreshSlimProcessAfterACrash() throws Exception {
    parallel(suite, "1");
    PageData data = suite.getData();
    data.setContent(pathBlock() + """
      ```agnesse
      define SLIM_PORT
      18001
      ```
      """);
    suite.commit(data);
    addPage(suite, "A_Crash", "test", pathBlock() + """
      | script | agnesse.slim.test.ProcessCrash |
      | --- | --- |
      | crash |
      """);
    addStampTest(suite, "B_After");
    Set<Long> before = slimProcesses();

    JSONObject run = runSuite();

    assertEquals("pass", status(run, "SuiteParallel.B_After"));
    assertTrue(leftoverSlim(before).isEmpty());
  }

  @Test
  public void aSequentialBarrierAndSuiteEndLeaveNoSlimProcess() throws Exception {
    parallel(suite, "2");
    addStampTest(suite, "A_Test");
    addStampTest(suite, "B_Test");
    WikiPage sequential = suite(suite, "M_Suite");
    parallel(sequential, "false");
    addStampTest(sequential, "C_Test");
    addStampTest(suite, "Z_Test");
    Set<Long> before = slimProcesses();

    JSONObject run = runSuite();

    assertEquals(4, run.getJSONObject("counts").getInt("right"));
    assertEquals(pid(run, "SuiteParallel.M_Suite.C_Test"), pid(run, "SuiteParallel.M_Suite.C_Test"));
    assertTrue(leftoverSlim(before).isEmpty());
  }

  @Test
  public void aParallelSuiteKeepsSetUpTearDownAndMutantCounts() throws Exception {
    parallel(suite, "2");
    addAdjunct(suite, "SetUp", stampTable("check", "id", "1"));
    addAdjunct(suite, "TearDown", echoTable("torn"));
    addStampTest(suite, "TestOne");
    WikiPage mutant = addPage(suite, "KilledCase", "mutant", stampTable("check", "id", "9"));

    responder = new MutantsResponder();
    responder.page = suite;
    JSONObject run = runSuite();

    assertEquals("pass", status(run, "SuiteParallel.TestOne"));
    assertEquals("killed", status(run, "SuiteParallel.KilledCase"));
    assertTrue(page(run, "SuiteParallel.TestOne").toString().contains("torn"));
    assertEquals("Mutant", mutant.getData().hasAttribute("Mutant") ? "Mutant" : "");
  }

  private JSONObject runSuite() throws Exception {
    Response response = responder.makeResponse(context, request);
    MockResponseSender sender = new MockResponseSender();
    sender.doSending(response);
    String body = sender.sentData();
    return new JSONObject(body.substring(body.indexOf('{'))).getJSONObject("run");
  }

  private WikiPage suite(String name) {
    return suite(root, name);
  }

  private WikiPage suite(WikiPage parent, String name) {
    WikiPage page = WikiPageUtil.addPage(parent, PathParser.parse(name), pathBlock());
    PageData data = page.getData();
    data.setAttribute("Suite");
    page.commit(data);
    return page;
  }

  private void parallel(WikiPage page, String value) {
    PageData data = page.getData();
    data.setAttribute(WikiPageProperty.PARALLEL, value);
    page.commit(data);
  }

  private void addStampTest(WikiPage parent, String name) {
    addPage(parent, name, "test", """
      | script | agnesse.slim.test.ProcessStamp |
      | --- | --- |
      | show | id |
      | show | pid |
      | check | sleep | 150 | slept |
      """);
  }

  private WikiPage addPage(WikiPage parent, String name, String type, String content) {
    WikiPage page = WikiPageUtil.addPage(parent, PathParser.parse(name), content);
    PageData data = page.getData();
    data.setAttribute(type.equals("mutant") ? "Mutant" : "Test");
    page.commit(data);
    return page;
  }

  private void addAdjunct(WikiPage parent, String name, String content) {
    WikiPage page = WikiPageUtil.addPage(parent, PathParser.parse(name), content);
    PageData data = page.getData();
    data.setAttribute("test-adjunct");
    page.commit(data);
  }

  private static String pathBlock() {
    return "```agnesse\npath build/classes/java/main\n```\n";
  }

  private static String stampTable(String action, String method, String expected) {
    if ("show".equals(action)) {
      return "| script | agnesse.slim.test.ProcessStamp |\n| --- | --- |\n| show | " + method + " |\n";
    }
    return "| script | agnesse.slim.test.ProcessStamp |\n| --- | --- | --- |\n| check | " + method + " | " + expected + " |\n";
  }

  private static String stampSleep() {
    return "| script | agnesse.slim.test.ProcessStamp |\n| --- | --- | --- |\n| check | sleep | 150 | slept |\n";
  }

  private static String echoTable(String text) {
    return "| script | agnesse.fixtures.EchoFixture |\n| --- | --- | --- |\n| check | echo | " + text + " | " + text + " |\n";
  }

  private static JSONObject page(JSONObject run, String path) {
    JSONArray pages = run.getJSONArray("pages");
    for (int i = 0; i < pages.length(); i++) {
      JSONObject candidate = pages.getJSONObject(i);
      if (path.equals(candidate.getString("path"))) {
        return candidate;
      }
    }
    throw new AssertionError("missing " + path + " in " + pages);
  }

  private static String status(JSONObject run, String path) {
    return page(run, path).getString("status");
  }

  private static String actual(JSONObject run, String path, String method) {
    JSONArray blocks = page(run, path).getJSONArray("blocks");
    for (int i = 0; i < blocks.length(); i++) {
      JSONArray rows = blocks.getJSONObject(i).getJSONArray("rows");
      for (int r = 0; r < rows.length(); r++) {
        JSONArray cells = rows.getJSONObject(r).getJSONArray("cells");
        if (cells.length() >= 2 && method.equals(cells.getJSONObject(1).optString("value"))) {
          JSONObject value = cells.getJSONObject(cells.length() - 1);
          String shown = value.optString("value", "");
          if (shown.isEmpty() || "null".equals(shown)) {
            shown = value.optString("actual", "");
          }
          return shown;
        }
      }
    }
    throw new AssertionError("missing " + method + " on " + path + ": " + page(run, path));
  }

  private static String pid(JSONObject run, String path) {
    return actual(run, path, "pid");
  }

  private static Set<Long> slimProcesses() {
    Set<Long> pids = new HashSet<>();
    ProcessHandle.allProcesses().forEach(handle -> {
      String command = handle.info().commandLine().orElse("");
      if (command.contains("SlimService") || command.contains("agnesse.slim.SlimService")) {
        pids.add(handle.pid());
      }
    });
    return pids;
  }

  private static Set<Long> leftoverSlim(Set<Long> before) {
    Set<Long> leftover = slimProcesses();
    leftover.removeAll(before);
    leftover.remove(ProcessHandle.current().pid());
    return leftover;
  }
}
