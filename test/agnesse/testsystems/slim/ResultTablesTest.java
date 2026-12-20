package agnesse.testsystems.slim;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ResultTablesTest {
  @Test
  public void aLibraryScenarioDefinitionIsOmitted() {
    MarkdownTable table = MarkdownTable.parse("| scenario | greet |\n| --- | --- |\n| note | hi |\n");
    table.setOrigin("ScenarioLibrary");

    assertFalse(ResultTables.emit(table));
  }

  @Test
  public void aPageScenarioDefinitionIsKept() {
    MarkdownTable table = MarkdownTable.parse("| scenario | greet |\n| --- | --- |\n| note | hi |\n");
    table.setOrigin("Calls");

    assertTrue(ResultTables.emit(table));
  }

  @Test
  public void aLibraryScriptTableIsKept() {
    MarkdownTable table = MarkdownTable.parse("| script |\n| --- |\n| note | hi |\n");
    table.setOrigin("ScenarioLibrary");

    assertTrue(ResultTables.emit(table));
  }

  @Test
  public void anEmptyLibraryTableIsKept() {
    MarkdownTable table = MarkdownTable.parse("|\n");
    table.setOrigin("ScenarioLibrary");

    assertTrue(ResultTables.emit(table));
    assertTrue(ResultTables.emit(null));
  }
}
