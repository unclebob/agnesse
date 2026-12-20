package agnesse.responders.run;

import agnesse.AgNesseContext;
import agnesse.http.MockRequest;
import agnesse.http.MockResponseSender;
import agnesse.http.Response;
import agnesse.testutil.AgNesseUtil;
import agnesse.wiki.PageData;
import agnesse.wiki.PathParser;
import agnesse.wiki.WikiPage;
import agnesse.wiki.WikiPageUtil;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static util.RegexTestCase.assertNotSubString;
import static util.RegexTestCase.assertSubString;

public class MutantsResponderTest {
  private MockRequest request;
  private MutantsResponder responder;
  private WikiPage root;
  private WikiPage suite;
  private AgNesseContext context;
  private final String passFixture = "|script|agnesse.fixtures.EchoFixture|\n|check|echo|ok|ok|\n";
  private final String failFixture = "|script|agnesse.fixtures.EchoFixture|\n|check|echo|ok|bad|\n";

  @Before
  public void setUp() throws Exception {
    context = AgNesseUtil.makeTestContext();
    root = context.getRootPage();
    PageData data = root.getData();
    data.setContent("!path classes\n!path lib/dummy.jar\n");
    root.commit(data);
    suite = WikiPageUtil.addPage(root, PathParser.parse("SuitePage"), "This is the test suite\n");
    addPage(suite, "Ordinary", "Test", passFixture);
    addPage(suite, "KilledCase", "Mutant", failFixture);
    addPage(suite, "SurvivedCase", "Mutant", passFixture);

    request = new MockRequest();
    request.setResource("SuitePage");
    request.addInput("debug", "");
    responder = new MutantsResponder();
    responder.page = suite;
  }

  @After
  public void tearDown() throws Exception {
    AgNesseUtil.destroyTestContext();
  }

  @Test
  public void aMutantsRunOnASuiteIncludesTestsAndMutants() throws Exception {
    String results = run();
    assertSubString("\"path\":\"SuitePage.Ordinary\"", results);
    assertSubString("\"path\":\"SuitePage.KilledCase\"", results);
    assertSubString("\"path\":\"SuitePage.SurvivedCase\"", results);
    assertSubString("\"status\":\"killed\"", results);
    assertSubString("\"status\":\"survived\"", results);
    assertSubString("Test Summaries", results);
  }

  @Test
  public void aMutantsRunOnATestPageRunsTheParentAndItsMutantChildren() throws Exception {
    WikiPage parent = addPage(root, "ParentTest", "Test", passFixture);
    addPage(parent, "KilledCase", "Mutant", failFixture);
    request.setResource("ParentTest");
    responder.page = parent;

    String results = run();
    assertSubString("\"path\":\"ParentTest\"", results);
    assertSubString("\"path\":\"ParentTest.KilledCase\"", results);
    assertSubString("\"status\":\"killed\"", results);
    assertSubString("Test Summaries", results);
    assertNotSubString("SuitePage.Ordinary", results);
  }

  private WikiPage addPage(WikiPage parent, String name, String type, String content) {
    WikiPage page = WikiPageUtil.addPage(parent, PathParser.parse(name), content);
    PageData data = page.getData();
    data.setAttribute(type);
    page.commit(data);
    return page;
  }

  private String run() throws Exception {
    Response response = responder.makeResponse(context, request);
    assertEquals(200, response.getStatus());
    return getResponseContent(response);
  }

  private String getResponseContent(Response response) throws IOException {
    MockResponseSender sender = new MockResponseSender();
    sender.doSending(response);
    return sender.sentData();
  }
}
