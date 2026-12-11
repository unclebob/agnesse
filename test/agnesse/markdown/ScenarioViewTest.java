package agnesse.markdown;

import agnesse.wiki.SystemVariableSource;
import agnesse.wiki.WikiPage;
import agnesse.wiki.fs.FileSystemPageFactory;
import agnesse.wiki.fs.MemoryFileSystem;
import agnesse.wiki.fs.WikiFiles;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ScenarioViewTest {
  private MemoryFileSystem fileSystem;
  private WikiPage root;

  @Before
  public void setUp() throws Exception {
    fileSystem = new MemoryFileSystem();
    fileSystem.makeFile(new File("root/_root.md"), """
      { "type": "static" }
      | scenario | secret |
      | --- |
      | note | root-secret |
      """);
    root = new FileSystemPageFactory(fileSystem, new WikiFiles(fileSystem))
      .makePage(new File("root"), "root", null, new SystemVariableSource());
  }

  @Test
  public void aScriptCallShowsTheScenarioBodyCollapsedAndUncolored() throws Exception {
    page("Calls", """
      { "type": "test" }
      ```java
      scenarios Secret
      ```
      ```agnesse
      define Hidden
      nope
      ```
      | scenario | greet | name |
      | --- | --- | --- |
      | note | first-body |

      | scenario | greet | name |
      | --- | --- | --- |
      | note | second-body |

      | script | echo fixture |
      | --- |
      | greet | world |
      | greet | there |
      | check | echo | hi | hi |
      | Check | echo | hi | hi |
      | check not | echo | hi | no |
      | ensure | echo | hi |
      | reject | echo | no |
      | show | echo | hi |
      | note | hi |
      | start | echo fixture |
      | # comment |
      | * star |
      """);
    scenario("Calls", "check", "keyword-check");
    scenario("Calls", "Check", "keyword-Check");
    scenario("Calls", "check not", "keyword-check-not");
    scenario("Calls", "ensure", "keyword-ensure");
    scenario("Calls", "reject", "keyword-reject");
    scenario("Calls", "show", "keyword-show");
    scenario("Calls", "note", "keyword-note");
    scenario("Calls", "start", "keyword-start");
    scenario("Calls", "# comment", "keyword-hash");
    scenario("Calls", "* star", "keyword-star");
    fileSystem.makeFile(new File("root/Secret.md"), """
      { "type": "static" }
      | scenario | secret |
      | --- |
      | note | secret-step |
      """);
    fileSystem.makeFile(new File("root/Hidden.md"), """
      { "type": "static" }
      | scenario | hidden |
      | --- |
      | note | hidden-step |
      """);

    String html = html("Calls");

    assertTrue(html.contains("<tr><td data-slim=\"greet\">"));
    assertFalse(shown(html).contains("second-body"));
    assertFalse(shown(html).contains("first-body"));
    assertFalse(html.contains("scenario-call"));
    assertFalse(html.contains("scenario-toggle"));
    assertFalse(html.contains("scenario-line"));
    assertFalse(html.contains("scenario-body"));
    assertFalse(html.contains("<td colspan"));
    assertFalse(html.contains("secret-step"));
    assertFalse(html.contains("hidden-step"));
  }

  @Test
  public void aNestedScenarioAndASelfCallBothStop() throws Exception {
    page("Calls", """
      { "type": "test" }
      | scenario | greet | name |
      | --- | --- | --- |
      | note | hello @name |

      | scenario | nest |
      | --- |
      | greet | world |

      | scenario | loop |
      | --- |
      | note | once | |
      | loop |

      | script |
      | --- |
      | nest |
      | loop |
      """);

    String html = html("Calls");

    assertTrue(html.contains("<tr><td data-slim=\"nest\">"));
    assertTrue(html.contains("<tr><td data-slim=\"loop\">"));
    assertFalse(shown(html).contains("hello @name"));
    assertFalse(shown(html).contains("<td>once</td>"));
    assertFalse(html.contains("scenario-call"));
    assertFalse(html.contains("scenario-line"));
  }

  @Test
  public void theHeaderRowIsNotACallEvenWhenItsNameIsAScenario() throws Exception {
    page("Calls", """
      { "type": "test" }
      | scenario | script |
      | --- |
      | note | not-the-header |

      | script |
      | --- |
      | script |
      """);

    assertTrue(html("Calls").contains("<tr><td data-slim=\"script\">"));
    assertFalse(shown(html("Calls")).contains("not-the-header"));
    assertFalse(html("Calls").contains("scenario-call"));
  }

  @Test
  public void aDecisionRowShowsTheScenarioAndTheHeaderDoesNot() throws Exception {
    page("Calls", """
      { "type": "test" }
      | scenario | make greeting | name |
      | --- | --- | --- |
      | note | hello @name |

      | make greeting |
      | --- |
      | name |
      | world |
      """);

    String html = html("Calls");

    assertTrue(html.contains("<tr><td data-slim=\"world\">"));
    assertFalse(html.contains("scenario-call"));
    assertFalse(shown(html).contains("hello @name"));
  }

  @Test
  public void aDecisionTableUsesTheSameNameAsTheScenario() throws Exception {
    page("Calls", """
      { "type": "test" }
      | scenario | ping |
      | --- |
      | note | ping-body |

      | scenario | a | mid | b |
      | --- | --- | --- |
      | note | short-word |

      | ping |
      | --- |
      | value |
      | one |

      | a b |
      | --- |
      | mid |
      | x |
      """);

    String html = html("Calls");

    assertTrue(html.contains("<tr><td data-slim=\"one\">"));
    assertTrue(html.contains("<tr><td data-slim=\"x\">"));
    assertFalse(html.contains("scenario-call"));
    assertFalse(shown(html).contains("ping-body"));
    assertFalse(shown(html).contains("short-word"));
  }

  @Test
  public void emptyCellsStayWhenTheyAreTheWholeRow() throws Exception {
    page("Calls", """
      { "type": "test" }
      | scenario | pad |
      | --- | --- |
      | note | | |
      |  |

      | script |
      | --- |
      | pad |
      |  |
      """);

    String html = html("Calls");

    assertTrue(html.contains("<tr><td data-slim=\"pad\">"));
    assertFalse(shown(html).contains("<td>note</td>"));
    assertTrue(html.contains("data-slim=\"\""));
  }

  @Test
  public void aSemicolonEndsTheCalledName() throws Exception {
    page("Calls", """
      { "type": "test" }
      | scenario | do it | extra |
      | --- | --- | --- |
      | note | stopped-step |

      | script |
      | --- |
      | do it; | ignored | more |
      """);

    assertTrue(html("Calls").contains("data-slim=\"do it;\""));
    assertFalse(shown(html("Calls")).contains("stopped-step"));
  }

  @Test
  public void aLibraryScenarioIsFoundAndANearerOneWins() throws Exception {
    fileSystem.makeFile(new File("root/ScenarioLibrary.md"), """
      { "type": "test-adjunct" }
      | scenario | greet |
      | --- |
      | note | outer-body |
      """);
    fileSystem.makeFile(new File("root/Parent.md"), "{ \"type\": \"static\" }\n");
    fileSystem.makeFile(new File("root/Parent/ScenarioLibrary.md"), """
      { "type": "test-adjunct" }
      | scenario | greet |
      | --- |
      | note | inner-body |

      | scenario | only inner |
      | --- |
      | note | inner-only |
      """);
    page("Parent/Calls", """
      { "type": "test" }
      | script |
      | --- |
      | greet |
      | only inner |
      """);

    String html = root.getChildPage("Parent").getChildPage("Calls").getHtml();

    assertTrue(html.contains("<tr><td data-slim=\"greet\">"));
    assertTrue(html.contains("<tr><td data-slim=\"only inner\">"));
    assertFalse(html.contains("inner-body"));
    assertFalse(html.contains("outer-body"));
    assertFalse(html.contains("inner-only"));
  }

  @Test
  public void setUpIsUsedUnlessThePageDefinesTheScenario() throws Exception {
    fileSystem.makeFile(new File("root/SetUp.md"), """
      { "type": "test-adjunct" }
      | scenario | prepared |
      | --- |
      | note | setup-step |

      | scenario | greet |
      | --- |
      | note | setup-greet |
      """);
    page("Calls", """
      { "type": "test" }
      | scenario | greet |
      | --- |
      | note | page-greet |

      | script |
      | --- |
      | prepared |
      | greet |
      """);

    String html = html("Calls");

    assertTrue(html.contains("<tr><td data-slim=\"prepared\">"));
    assertTrue(html.contains("<tr><td data-slim=\"greet\">"));
    assertTrue(html.contains("page-greet"));
    assertFalse(shown(html).contains("page-greet"));
    assertFalse(html.contains("setup-step"));
    assertFalse(html.contains("setup-greet"));
  }

  @Test
  public void aFalseLibrarySettingSkipsLibrariesAndTrueDoesNot() throws Exception {
    fileSystem.makeFile(new File("root/ScenarioLibrary.md"), """
      { "type": "test-adjunct" }
      | scenario | greet |
      | --- |
      | note | library-step |
      """);
    page("Off", """
      { "type": "test" }
      ```agnesse
      define INCLUDE_SCENARIO_LIBRARIES
      False
      ```
      | script |
      | --- |
      | greet |
      """);
    page("On", """
      { "type": "test" }
      ```agnesse
      define INCLUDE_SCENARIO_LIBRARIES
      true
      ```
      | script |
      | --- |
      | greet |
      """);

    assertTrue(html("Off").contains("<tr><td data-slim=\"greet\">"));
    assertTrue(html("On").contains("<tr><td data-slim=\"greet\">"));
    assertFalse(html("Off").contains("library-step"));
    assertFalse(html("On").contains("library-step"));
  }

  @Test
  public void suiteBoundariesDoNotReadSetUp() throws Exception {
    fileSystem.makeFile(new File("root/SetUp.md"), """
      { "type": "test-adjunct" }
      | scenario | hidden |
      | --- |
      | note | hidden-step |
      """);
    page("SuiteSetUp", """
      { "type": "test" }
      | script |
      | --- |
      | hidden |
      """);
    page("SuiteTearDown", """
      { "type": "test" }
      | script |
      | --- |
      | hidden |
      """);

    assertFalse(html("SuiteSetUp").contains("hidden-step"));
    assertFalse(html("SuiteTearDown").contains("hidden-step"));
    assertFalse(html("SuiteSetUp").contains("scenario-call"));
  }

  @Test
  public void includedPagesAndASelfReferenceAreReadOnce() throws Exception {
    fileSystem.makeFile(new File("root/Other.md"), """
      { "type": "static" }
      | scenario | greet |
      | --- |
      | note | from-scenarios |
      """);
    fileSystem.makeFile(new File("root/Extra.md"), """
      { "type": "static" }
      | scenario | extra |
      | --- |
      | note | from-include |
      """);
    page("Calls", """
      { "type": "test" }
      ```agnesse
      scenarios Other
      ```
      ```agnesse
      include Extra
      ```
      ```agnesse
      scenarios Calls
      ```
      ```agnesse
      scenarios
      ```
      ```agnesse
      ```
      | scenario |
      | --- |
      ```agnesse
      scenarios !!!
      ```
      ```agnesse
      scenarios MissingPage
      ```
      | scenario | own |
      | --- |
      | note | own-step |

      | script |
      | --- |
      | greet |
      | extra |
      | own |
      """);

    String html = html("Calls");

    assertTrue(html.contains("<tr><td data-slim=\"greet\">"));
    assertTrue(html.contains("<tr><td data-slim=\"extra\">"));
    assertTrue(html.contains("<tr><td data-slim=\"own\">"));
    assertTrue(html.contains("own-step"));
    assertFalse(shown(html).contains("own-step"));
    assertFalse(html.contains("from-scenarios"));
    assertFalse(shown(html).contains("from-include"));
    assertFalse(html.contains("root-secret"));
  }

  @Test
  public void aStaticPageDoesNotCollectScenarios() throws Exception {
    page("Plain", """
      { "type": "static" }
      | scenario | greet | name |
      | --- | --- | --- |
      | note | hello |

      | script |
      | --- |
      | greet | world |
      """);

    String html = html("Plain");

    assertTrue(html.contains("greet"));
    assertTrue(html.contains("world"));
    assertFalse(html.contains("scenario-call"));
    assertFalse(html.contains("data-slim"));
  }

  private void page(String path, String content) throws Exception {
    fileSystem.makeFile(new File("root/" + path + ".md"), content);
  }

  private void scenario(String path, String name, String step) throws Exception {
    String file = "root/" + path + ".md";
    String content = fileSystem.getContent(new File(file));
    fileSystem.makeFile(new File(file), content + """

      | scenario | %s |
      | --- |
      | note | %s |
      """.formatted(name, step));
  }

  private String html(String path) {
    WikiPage page = root;
    for (String name : path.split("/")) {
      page = page.getChildPage(name);
    }
    return page.getHtml();
  }

  private static String shown(String html) {
    int at = earliest(html, "class=\"agnesse-table script\"", "class=\"agnesse-table decision\"");
    return at < 0 ? "" : html.substring(at);
  }

  private static int earliest(String html, String first, String second) {
    int a = html.indexOf(first);
    int b = html.indexOf(second);
    if (a < 0) {
      return b;
    }
    if (b < 0) {
      return a;
    }
    return Math.min(a, b);
  }

}
