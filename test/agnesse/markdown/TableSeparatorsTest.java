package agnesse.markdown;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TableSeparatorsTest {
  @Test
  public void aDashRowIsASeparator() {
    String supplied = TableSeparators.supply("""
      | a | b |
      | --- | --- |
      | 1 | 2 |
      """);

    assertTrue(supplied, supplied.contains("| --- | --- |"));
    assertTrue(TableSeparators.isRow("| --- |"));
    assertFalse(TableSeparators.isRow("not a row"));
  }

  @Test
  public void aShortSeparatorGrowsToTheWidestRow() {
    String supplied = TableSeparators.supply("""
      | a |
      | --- |
      | 1 | 2 | 3 |
      """);

    assertTrue(supplied, supplied.contains("| --- | --- | --- |"));
  }
}
