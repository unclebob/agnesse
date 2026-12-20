package agnesse.testsystems.slim;

import agnesse.markdown.SlimTableHeading;
import agnesse.wiki.TestAdjunct;

/**
 * Which executed tables belong in a page result.
 *
 * A scenario definition from {@code ScenarioLibrary} is omitted. The call still
 * carries the invoked body. A definition written on the test page stays.
 */
public final class ResultTables {
  private ResultTables() {
  }

  public static boolean emit(MarkdownTable table) {
    return !libraryScenario(table);
  }

  static boolean libraryScenario(MarkdownTable table) {
    return table != null
      && TestAdjunct.SCENARIO_LIBRARY.equals(table.origin())
      && scenario(table);
  }

  private static boolean scenario(MarkdownTable table) {
    if (table.getRowCount() == 0 || table.getColumnCountInRow(0) == 0) {
      return false;
    }
    return "scenario".equals(SlimTableHeading.parse(table.originalCell(0, 0)).type());
  }
}
