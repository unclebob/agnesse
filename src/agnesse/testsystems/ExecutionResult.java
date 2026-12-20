package agnesse.testsystems;

import agnesse.wiki.TestAdjunct;

public enum ExecutionResult {
  ERROR,
  FAIL,
  IGNORE,
  /** A test page ran and checked nothing. Counted as a failure, not an ignore. */
  EMPTY,
  PASS,
  /** A mutant page failed an assertion. Counted as a passing page. */
  KILLED,
  /** A mutant page passed every assertion, or checked nothing. Counted as a failing page. */
  SURVIVED;

  @Override
  public String toString() {
	  return this.name().toLowerCase();
  }

  public static ExecutionResult getExecutionResult(String relativeName, TestSummary testSummary) {
    return getExecutionResult(relativeName, testSummary, false);
  }
  
  public static ExecutionResult getExecutionResult(String relativeName, TestSummary testSummary, boolean wasInterrupted) {
    return getExecutionResult(relativeName, testSummary, wasInterrupted, false);
  }

  public static ExecutionResult getExecutionResult(String relativeName, TestSummary testSummary, boolean wasInterrupted, boolean mutant) {
    ExecutionResult result = classify(relativeName, testSummary, wasInterrupted);
    if (!mutant || wasInterrupted) {
      return result;
    }
    return mutantOutcome(result);
  }

  private static ExecutionResult classify(String relativeName, TestSummary testSummary, boolean wasInterrupted) {
    if (testSummary.getWrong() > 0 || wasInterrupted) {
      return FAIL;
    } else if (testSummary.getExceptions() > 0) {
      return ERROR;
    } else if (!isSuiteMetaPage(relativeName) && executedNoAssertions(testSummary)) {
      return EMPTY;
    } else if (testSummary.getIgnores() > 0 && testSummary.getRight() == 0) {
      return IGNORE;
    }
    return PASS;
  }

  /** The only place a mutant page's pass/fail is inverted. */
  public static ExecutionResult mutantOutcome(ExecutionResult result) {
    if (result == FAIL) {
      return KILLED;
    }
    if (result == PASS || result == EMPTY) {
      return SURVIVED;
    }
    return result;
  }

  public static String mutantStatus(String status) {
    if (status == null) {
      return null;
    }
    return mutantOutcome(ExecutionResult.valueOf(status.toUpperCase())).toString();
  }

  public static boolean failed(ExecutionResult result) {
    return result == FAIL || result == ERROR || result == EMPTY || result == SURVIVED;
  }

  public static boolean executedNoAssertions(TestSummary testSummary) { return testSummary.getRight() == 0 && testSummary.getWrong() == 0 && testSummary.getIgnores() == 0 && testSummary.getExceptions() == 0; }
  
  public static ExecutionResult getExecutionResult(TestSummary testSummary) {
    if (testSummary.getWrong() > 0) {
      return FAIL;
    } else if (testSummary.getExceptions() > 0) {
      return ERROR;
    } else if (testSummary.getRight() > 0) {
      return PASS;
    }
    return IGNORE;
  }
  
  public static boolean isSuiteMetaPage(String relativeName) {
    return relativeName != null && (samePage(relativeName, TestAdjunct.SUITE_SET_UP)
        || samePage(relativeName, TestAdjunct.SUITE_TEAR_DOWN));
  }

  private static boolean samePage(String relativeName, String name) {
    return relativeName.equals(name) || relativeName.endsWith("." + name);
  }

}
