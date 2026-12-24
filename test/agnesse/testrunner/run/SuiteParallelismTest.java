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
