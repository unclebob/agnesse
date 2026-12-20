package agnesse.results;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PageCountsTest {

  @Test
  public void aMutantPageInvertsPassFailAndEmpty() {
    assertEquals("survived", PageCounts.status("Mutant", counts(1, 0, 0, 0, 0), true));
    assertEquals("killed", PageCounts.status("Mutant", counts(1, 1, 0, 0, 0), true));
    assertEquals("killed", PageCounts.status("Mutant", counts(0, 1, 0, 0, 0), true));
    assertEquals("survived", PageCounts.status("Mutant", counts(0, 0, 0, 0, 0), true));
    assertEquals("error", PageCounts.status("Mutant", counts(0, 0, 0, 1, 0), true));
    assertEquals("error", PageCounts.status("Mutant", counts(1, 0, 0, 0, 1), true));
    assertEquals("ignore", PageCounts.status("Mutant", counts(0, 0, 1, 0, 0), true));
    assertEquals("pass", PageCounts.status("Test", counts(1, 0, 0, 0, 0), false));
    assertEquals("fail", PageCounts.status("Test", counts(0, 1, 0, 0, 0), false));
  }

  @Test
  public void killedIsAPassingPageAndSurvivedIsAFailingPage() {
    assertFalse(RunDocument.failed("killed"));
    assertTrue(RunDocument.failed("survived"));
    assertTrue(RunDocument.failed("fail"));
    assertFalse(RunDocument.failed("pass"));
  }

  private static JSONObject counts(int right, int wrong, int ignored, int exceptions, int tableFailures) {
    return PageCounts.counts(right, wrong, ignored, exceptions, tableFailures);
  }
}
