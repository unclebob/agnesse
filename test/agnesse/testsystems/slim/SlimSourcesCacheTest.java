package agnesse.testsystems.slim;

import agnesse.testrunner.WikiTestPage;
import agnesse.wiki.WikiPage;
import agnesse.wiki.WikiPageUtil;
import agnesse.wiki.PathParser;
import agnesse.wiki.fs.InMemoryPage;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;

public class SlimSourcesCacheTest {

  @Test
  public void twoPagesShareSetUpTablesWithoutSharingMutations() {
    WikiPage root = wiki(
      "SetUp", table("ready"),
      "One", table("one"),
      "Two", table("two")
    );

    MarkdownTable first = table(collect(root.getChildPage("One")), "ready");
    first.substitute(0, 0, "changed");
    MarkdownTable second = table(collect(root.getChildPage("Two")), "ready");

    assertEquals("ready", second.getCellContents(0, 0));
    assertNotSame(first, second);
  }

  @Test
  public void rewritingSetUpIsVisibleOnTheNextPage() throws Exception {
    WikiPage root = wiki(
      "SetUp", table("before"),
      "One", table("one"),
      "Two", table("two")
    );
    assertEquals("before", table(collect(root.getChildPage("One")), "before").getCellContents(0, 0));

    WikiPage setUp = root.getChildPage("SetUp");
    var data = setUp.getData();
    data.setContent(table("after"));
    setUp.commit(data);

    assertEquals("after", table(collect(root.getChildPage("Two")), "after").getCellContents(0, 0));
  }

  @Test
  public void rewritingAScenarioLibraryIsVisibleOnTheNextPage() throws Exception {
    WikiPage root = wiki(
      "ScenarioLibrary", scenario("greet", "hello"),
      "One", table("one"),
      "Two", table("two")
    );
    assertEquals("hello", collect(root.getChildPage("One")).tables().get(0).getCellContents(1, 1));

    WikiPage library = root.getChildPage("ScenarioLibrary");
    var data = library.getData();
    data.setContent(scenario("greet", "hi"));
    library.commit(data);

    assertEquals("hi", collect(root.getChildPage("Two")).tables().get(0).getCellContents(1, 1));
  }

  private static WikiPage wiki(String... nameAndBody) {
    WikiPage root = InMemoryPage.makeRoot("RooT");
    for (int i = 0; i < nameAndBody.length; i += 2) {
      WikiPageUtil.addPage(root, PathParser.parse(nameAndBody[i]), nameAndBody[i + 1]);
    }
    return root;
  }

  private static SlimSources collect(WikiPage page) {
    return SlimSources.collect(new WikiTestPage(page));
  }

  private static String table(String head) {
    return "| " + head + " |\n| --- |\n";
  }

  private static String scenario(String name, String step) {
    return "| scenario | " + name + " |\n| --- | --- |\n| note | " + step + " |\n";
  }

  private static MarkdownTable table(SlimSources sources, String head) {
    return sources.tables().stream()
      .filter(table -> head.equals(table.getCellContents(0, 0)))
      .findFirst()
      .orElseThrow();
  }
}
