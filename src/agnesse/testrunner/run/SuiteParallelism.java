package agnesse.testrunner.run;

import agnesse.wiki.PageData;
import agnesse.wiki.PageType;
import agnesse.wiki.WikiPage;
import agnesse.wiki.WikiPageProperty;

/**
 * How a suite runs its descendants. Unset inherits the parent. Sequential
 * is explicit. Parallel suites cap concurrent Slim processes at {@link #coreLimit()}.
 */
public final class SuiteParallelism {
  private enum Kind { UNSET, SEQUENTIAL, PARALLEL }

  private static final SuiteParallelism UNSET = new SuiteParallelism(Kind.UNSET, 1);
  private static final SuiteParallelism SEQUENTIAL = new SuiteParallelism(Kind.SEQUENTIAL, 1);

  private final Kind kind;
  private final int coreLimit;

  private SuiteParallelism(Kind kind, int coreLimit) {
    this.kind = kind;
    this.coreLimit = coreLimit;
  }

  public static SuiteParallelism unset() {
    return UNSET;
  }

  public static SuiteParallelism sequential() {
    return SEQUENTIAL;
  }

  public static SuiteParallelism unbounded() {
    return new SuiteParallelism(Kind.PARALLEL, Math.max(1, Runtime.getRuntime().availableProcessors()));
  }

  public static SuiteParallelism limited(int cores) {
    if (cores < 1) {
      throw new IllegalArgumentException("core limit must be a positive integer");
    }
    return new SuiteParallelism(Kind.PARALLEL, cores);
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
    if (stored == null || stored.isBlank()) {
      return unset();
    }
    if ("false".equals(stored)) {
      return sequential();
    }
    if ("true".equals(stored)) {
      return unbounded();
    }
    return limited(Integer.parseInt(stored));
  }

  public boolean isUnset() {
    return kind == Kind.UNSET;
  }

  public boolean parallel() {
    return kind == Kind.PARALLEL;
  }

  public int coreLimit() {
    return coreLimit;
  }

  /**
   * Unset inherits the ancestor. Sequential ancestors force sequential work.
   * Nested parallel suites keep the tighter core limit.
   */
  public SuiteParallelism under(SuiteParallelism ancestor) {
    if (kind == Kind.UNSET) {
      return ancestor == null || ancestor.isUnset() ? sequential() : ancestor;
    }
    if (ancestor == null || !ancestor.parallel() || kind != Kind.PARALLEL) {
      return sequential();
    }
    return limited(Math.min(coreLimit, ancestor.coreLimit));
  }
}
