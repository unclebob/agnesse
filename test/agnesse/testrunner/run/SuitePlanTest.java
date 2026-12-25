package agnesse.testrunner.run;

import agnesse.AgNesseContext;
import agnesse.testutil.AgNesseUtil;
import agnesse.wiki.PageData;
import agnesse.wiki.PathParser;
import agnesse.wiki.WikiPage;
import agnesse.wiki.WikiPageProperty;
import agnesse.wiki.WikiPageUtil;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SuitePlanTest {
  private AgNesseContext context;
  private WikiPage root;

  @Before
  public void setUp() throws Exception {
    context = AgNesseUtil.makeTestContext();
    root = context.getRootPage();
  }

  @After
  public void tearDown() throws Exception {
    AgNesseUtil.destroyTestContext();
  }

  @Test
  public void aNonSuiteRootKeepsThePagesAsTests() {
    WikiPage test = page(root, "TestOne", "Test");

    SuitePlan.Node plan = SuitePlan.build(test, List.of(test));

    assertEquals(1, plan.pages().size());
    assertEquals("TestOne", plan.pages().get(0).getName());
  }

  @Test
  public void anXrefPageStaysOnTheSuiteThatAskedForIt() {
    WikiPage suite = page(root, "SuitePlan", "Suite");
    WikiPage xref = page(root, "TestXref", "Test");

    SuitePlan.SuiteNode plan = (SuitePlan.SuiteNode) SuitePlan.build(suite, List.of(xref));

    assertEquals(1, plan.children().size());
    assertTrue(plan.children().get(0) instanceof SuitePlan.TestNode);
    assertEquals("TestXref", plan.pages().get(0).getName());
  }

  @Test
  public void aDuplicateCrossReferenceIsPlacedOnce() {
    WikiPage suite = page(root, "SuitePlan", "Suite");
    WikiPage xref = page(root, "TestXref", "Test");

    SuitePlan.SuiteNode plan = (SuitePlan.SuiteNode) SuitePlan.build(suite, List.of(xref, xref));

    assertEquals(1, plan.pages().size());
    assertEquals("TestXref", plan.pages().get(0).getName());
  }

  @Test
  public void anUnsetNestedSuiteKeepsAnUnsetMode() {
    WikiPage suite = page(root, "SuitePlan", "Suite");
    PageData data = suite.getData();
    data.setAttribute(WikiPageProperty.PARALLEL, "2");
    suite.commit(data);
    WikiPage nested = page(suite, "SuiteChild", "Suite");
    WikiPage test = page(nested, "TestOne", "Test");

    SuitePlan.SuiteNode plan = (SuitePlan.SuiteNode) SuitePlan.build(suite, List.of(test));
    SuitePlan.SuiteNode child = (SuitePlan.SuiteNode) plan.children().get(0);

    assertTrue(plan.mode().parallel());
    assertEquals(2, plan.mode().coreLimit());
    assertTrue(child.mode().isUnset());
    assertFalse(child.mode().parallel());
  }

  private WikiPage page(WikiPage parent, String name, String type) {
    WikiPage created = WikiPageUtil.addPage(parent, PathParser.parse(name), name + "\n");
    PageData data = created.getData();
    data.setAttribute(type);
    created.commit(data);
    return created;
  }
}
