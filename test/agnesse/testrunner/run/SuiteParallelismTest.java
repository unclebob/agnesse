package agnesse.testrunner.run;

import agnesse.wiki.PageData;
import agnesse.wiki.WikiPageProperty;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SuiteParallelismTest {

  @Test
  public void omittedParallelIsSequential() {
    SuiteParallelism mode = SuiteParallelism.from(new PageData("suite", suiteProperties()));

    assertFalse(mode.parallel());
    assertEquals(1, mode.coreLimit());
  }

  @Test
  public void aMissingOrNonSuitePageIsSequential() {
    assertFalse(SuiteParallelism.from((agnesse.wiki.WikiPage) null).parallel());
    assertFalse(SuiteParallelism.from((PageData) null).parallel());
    assertFalse(SuiteParallelism.from(new PageData("test", new WikiPageProperty())).parallel());
  }

  @Test
  public void storedFalseAndBlankStaySequential() {
    PageData blank = new PageData("suite", suiteProperties());
    blank.setAttribute(WikiPageProperty.PARALLEL, " ");
    PageData off = new PageData("suite", suiteProperties());
    off.setAttribute(WikiPageProperty.PARALLEL, "false");

    assertFalse(SuiteParallelism.from(blank).parallel());
    assertFalse(SuiteParallelism.from(off).parallel());
  }

  @Test
  public void aNonPositiveCoreLimitIsRejected() {
    try {
      SuiteParallelism.limited(0);
      throw new AssertionError("expected a rejected core limit");
    } catch (IllegalArgumentException e) {
      assertEquals("core limit must be a positive integer", e.getMessage());
    }
  }

  @Test
  public void aMissingAncestorDoesNotEnableParallelWork() {
    assertFalse(SuiteParallelism.limited(2).under(null).parallel());
  }

  @Test
  public void parallelTrueUsesEveryAvailableCore() {
    PageData data = new PageData("suite", suiteProperties());
    data.setAttribute(WikiPageProperty.PARALLEL, "true");

    SuiteParallelism mode = SuiteParallelism.from(data);

    assertTrue(mode.parallel());
    assertEquals(Runtime.getRuntime().availableProcessors(), mode.coreLimit());
  }

  @Test
  public void parallelIntegerIsTheCoreLimit() {
    PageData data = new PageData("suite", suiteProperties());
    data.setAttribute(WikiPageProperty.PARALLEL, "3");

    SuiteParallelism mode = SuiteParallelism.from(data);

    assertTrue(mode.parallel());
    assertEquals(3, mode.coreLimit());
  }

  @Test
  public void aSequentialAncestorKeepsDescendantsSequential() {
    SuiteParallelism nested = SuiteParallelism.limited(4);

    SuiteParallelism effective = nested.under(SuiteParallelism.sequential());

    assertFalse(effective.parallel());
    assertEquals(1, effective.coreLimit());
  }

  @Test
  public void aNestedParallelSuiteNeverExceedsTheOuterCoreLimit() {
    SuiteParallelism nested = SuiteParallelism.limited(8).under(SuiteParallelism.limited(2));

    assertTrue(nested.parallel());
    assertEquals(2, nested.coreLimit());
  }

  @Test
  public void anUnboundedNestedSuiteInheritsTheOuterCoreLimit() {
    SuiteParallelism nested = SuiteParallelism.unbounded().under(SuiteParallelism.limited(3));

    assertEquals(3, nested.coreLimit());
  }

  private static WikiPageProperty suiteProperties() {
    WikiPageProperty properties = new WikiPageProperty();
    properties.set("Suite");
    return properties;
  }
}
