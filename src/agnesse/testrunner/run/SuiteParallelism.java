package agnesse.testrunner.run;

import agnesse.wiki.PageData;
import agnesse.wiki.PageType;
import agnesse.wiki.WikiPage;
import agnesse.wiki.WikiPageProperty;

/**
 * How a suite runs its descendants. Sequential is the default. Parallel
 * suites cap concurrent Slim processes at {@link #coreLimit()}.
 */
public final class SuiteParallelism {
  private static final SuiteParallelism SEQUENTIAL = new SuiteParallelism(false, 1);

  private final boolean parallel;
  private final int coreLimit;

  private SuiteParallelism(boolean parallel, int coreLimit) {
    this.parallel = parallel;
    this.coreLimit = coreLimit;
  }

  public static SuiteParallelism sequential() {
    return SEQUENTIAL;
  }

  public static SuiteParallelism unbounded() {
    return new SuiteParallelism(true, Math.max(1, Runtime.getRuntime().availableProcessors()));
  }

  public static SuiteParallelism limited(int cores) {
    if (cores < 1) {
      throw new IllegalArgumentException("core limit must be a positive integer");
    }
    return new SuiteParallelism(true, cores);
  }

  public static SuiteParallelism from(WikiPage page) {
    if (page == null || PageType.fromWikiPage(page) != PageType.SUITE) {
      return sequential();
    }
    return from(page.getData());
  }

  public static SuiteParallelism from(PageData data) {
    if (data == null || !data.hasAttribute(PageType.SUITE.toString())) {
      return sequential();
    }
    String stored = data.getAttribute(WikiPageProperty.PARALLEL);
    if (stored == null || stored.isBlank() || "false".equals(stored)) {
      return sequential();
    }
    if ("true".equals(stored)) {
      return unbounded();
    }
    return limited(Integer.parseInt(stored));
  }

  public boolean parallel() {
    return parallel;
  }

  public int coreLimit() {
    return coreLimit;
  }

  /** Sequential ancestors force sequential work. Nested parallel suites keep the tighter core limit. */
  public SuiteParallelism under(SuiteParallelism ancestor) {
    if (ancestor == null || !ancestor.parallel || !parallel) {
      return sequential();
    }
    return limited(Math.min(coreLimit, ancestor.coreLimit));
  }
}
