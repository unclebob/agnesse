package agnesse.wiki;

import static agnesse.wiki.PageType.*;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import agnesse.wiki.fs.InMemoryPage;
import org.junit.Test;

public class PageTypeTest {

  @Test
  public void fromString() {
    assertEquals(SUITE, PageType.fromString("Suite"));
    assertEquals(TEST, PageType.fromString(TEST.toString()));
    assertEquals(MUTANT, PageType.fromString("Mutant"));
    assertEquals(STATIC, PageType.fromString("Static"));

    try {
      PageType.fromString("unknown");
      fail("should have thrown an exception");
    } catch (IllegalArgumentException e) {
    }
  }

  @Test
  public void fromSuiteWikiPage() throws Exception {
    WikiPage page = createSuitePage();
    assertEquals(SUITE, PageType.fromWikiPage(page));
  }

  private WikiPage createSuitePage() throws Exception {
    WikiPage page = createDefaultPage();
    setPageTypeAttribute(page, SUITE);
    return page;
  }

  private void setPageTypeAttribute(WikiPage page, PageType attribute) throws Exception {
    PageData pageData = page.getData();
    pageData.setAttribute(attribute.toString(), "true");
    page.commit(pageData);
  }

  private WikiPage createDefaultPage() throws Exception {
    WikiPage page = InMemoryPage.makeRoot("RooT");
    return page;
  }

  @Test
  public void fromTestWikiPage() throws Exception {
    WikiPage page = createTestPage();
    assertEquals(PageType.TEST, PageType.fromWikiPage(page));
  }

  private WikiPage createTestPage() throws Exception {
    WikiPage page = createDefaultPage();
    setPageTypeAttribute(page, TEST);
    return page;
  }

  @Test
  public void fromNormalWikiPage() throws Exception {
    WikiPage page = createDefaultPage();
    assertEquals(STATIC, PageType.fromWikiPage(page));
  }

  private Collection<Object[]> pageTypeFromPageNameData() {
    List<Object[]> values = new ArrayList<>();

    addTestData(values, SUITE, "SuitePage");
    addTestData(values, SUITE, "PageSuite");
    addTestData(values, SUITE, "PageExamples");

    addTestData(values, TEST, "TestPage");
    addTestData(values, TEST, "PageTest");
    addTestData(values, TEST, "ExamplePage");
    addTestData(values, TEST, "PageExample");

    addTestData(values, STATIC, "NormalPage");
    addTestData(values, STATIC, "MutantPage");

    addTestData(values, STATIC, "PageHeader");
    addTestData(values, STATIC, "PageFooter");

    addTestData(values, STATIC, "ExamplesNormal");

    return values;
  }

  private static void addTestData(List<Object[]> values, PageType test,
      String string) {
    values.add(new Object[] { test, string});
  }

  @Test
  public void pageTypeFromPageName() {
    Collection<Object[]> testData = pageTypeFromPageNameData();

    for (Object[] testItem: testData) {
      PageType pageType = (PageType) testItem[0];
      String pageName = (String) testItem[1];
      assertEquals(pageType, getPageTypeForPageName(pageName));
    }
  }

  @Test
  public void frontMatterRoundTripsThroughThePageAttributes() throws Exception {
    WikiPage page = createDefaultPage();
    assertNull(PageType.parseFrontMatter(null));
    assertNull(PageType.parseFrontMatter("nope"));
    assertEquals(TEST, PageType.parseFrontMatter("test"));
    assertEquals("static", PageType.storedType(page.getData()));
    assertEquals("suite", PageType.storedType(createSuitePage().getData()));
    assertEquals("test", PageType.storedType(createTestPage().getData()));
    assertEquals(MUTANT, PageType.parseFrontMatter("mutant"));
    assertEquals("mutant", MUTANT.frontMatter());

    PageData data = page.getData();
    data.setAttribute(TEST.toString());
    PageType.applyTo(data.getProperties(), null);
    page.commit(data);
    assertEquals(STATIC, PageType.fromWikiPage(page));

    data = page.getData();
    PageType.applyTo(data.getProperties(), "static");
    page.commit(data);
    assertEquals(STATIC, PageType.fromWikiPage(page));

    data = page.getData();
    PageType.applyTo(data.getProperties(), "test-adjunct");
    page.commit(data);
    assertEquals(TEST_ADJUNCT, PageType.fromWikiPage(page));
    assertEquals("test-adjunct", PageType.storedType(page.getData()));
    assertEquals("test-adjunct", TEST_ADJUNCT.frontMatter());
    assertTrue(TestAdjunct.is(page));
    assertTrue(TestAdjunct.named("SetUp"));
    assertFalse(TestAdjunct.named(null));
    assertFalse(TestAdjunct.named("Plain"));

    data = page.getData();
    PageType.applyTo(data.getProperties(), "mutant");
    page.commit(data);
    assertEquals(MUTANT, PageType.fromWikiPage(page));
    assertEquals("mutant", PageType.storedType(page.getData()));
    assertTrue(PageType.runsAsTest(page));
    assertTrue(PageType.isMutant(page));
    assertFalse(PageType.runsAsTest(createSuitePage()));
  }

  @Test
  public void anIncludedPageNameDefaultsToTestAdjunct() {
    for (String name : new String[] {"SetUp", "TearDown", "SuiteSetUp", "SuiteTearDown", "ScenarioLibrary"}) {
      assertEquals(name, "test-adjunct", getPageTypeForPageName(name).toString());
    }
  }

}
