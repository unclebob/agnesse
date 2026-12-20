package agnesse.markdown;

import agnesse.wiki.PageData;
import agnesse.wiki.SystemVariableSource;
import agnesse.wiki.WikiPage;
import agnesse.wiki.fs.FileSystemPageFactory;
import agnesse.wiki.fs.MemoryFileSystem;
import agnesse.wiki.fs.WikiFiles;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class MarkdownPageVariableCacheTest {
  private MemoryFileSystem fileSystem;
  private WikiPage root;

  @Before
  public void setUp() throws Exception {
    fileSystem = new MemoryFileSystem();
    fileSystem.makeFile(new File("root/_root.md"), "");
    root = new FileSystemPageFactory(fileSystem, new WikiFiles(fileSystem))
      .makePage(new File("root"), "root", null, new SystemVariableSource());
  }

  @Test
  public void aSecondLookupSeesTheSameDefine() throws Exception {
    MarkdownPage notes = page("Notes", define("COLOR", "blue"));

    assertEquals("blue", notes.getVariable("COLOR"));
    assertEquals("blue", notes.getVariable("COLOR"));
    assertEquals("blue", notes.definedVariables().get("COLOR"));
  }

  @Test
  public void rewritingThePageFileIsVisibleOnTheSameInstance() throws Exception {
    MarkdownPage notes = page("Notes", define("COLOR", "blue"));
    assertEquals("blue", notes.getVariable("COLOR"));

    fileSystem.makeFile(new File("root/Notes.md"), define("COLOR", "green"));

    assertEquals("green", notes.getVariable("COLOR"));
    assertEquals("green", notes.getData().getContent().contains("green") ? "green" : notes.getVariable("COLOR"));
  }

  @Test
  public void rewritingAnIncludedPageIsVisibleOnTheHost() throws Exception {
    fileSystem.makeFile(new File("root/Helper.md"), define("FROM", "one"));
    WikiPage notes = page("Notes", """
      ```agnesse
      include Helper
      ```
      """);
    assertEquals("one", notes.getVariable("FROM"));

    fileSystem.makeFile(new File("root/Helper.md"), define("FROM", "two"));

    assertEquals("two", notes.getVariable("FROM"));
  }

  @Test
  public void rewritingAParentPageIsVisibleOnTheChild() throws Exception {
    fileSystem.makeFile(new File("root/Suite.md"), "{ \"type\": \"suite\" }\n" + define("MAX", "3"));
    fileSystem.makeFile(new File("root/Suite/Child.md"), "child\n");
    WikiPage child = root.getChildPage("Suite").getChildPage("Child");
    assertEquals("3", child.getVariable("MAX"));

    fileSystem.makeFile(new File("root/Suite.md"), "{ \"type\": \"suite\" }\n" + define("MAX", "9"));

    assertEquals("9", child.getVariable("MAX"));
  }

  @Test
  public void commitMakesTheNewDefineVisibleOnTheSameInstance() throws Exception {
    MarkdownPage notes = page("Notes", define("COLOR", "blue"));
    assertEquals("blue", notes.getVariable("COLOR"));

    PageData data = notes.getData();
    data.setContent(define("COLOR", "red"));
    notes.commit(data);

    assertEquals("red", notes.getVariable("COLOR"));
  }

  @Test
  public void definedVariablesIgnoresACallersMutation() throws Exception {
    MarkdownPage notes = page("Notes", define("COLOR", "blue"));
    Map<String, String> first = notes.definedVariables();
    first.put("COLOR", "mutated");
    first.put("EXTRA", "nope");

    assertEquals("blue", notes.getVariable("COLOR"));
    assertEquals("blue", notes.definedVariables().get("COLOR"));
    assertNull(notes.definedVariables().get("EXTRA"));
  }

  private MarkdownPage page(String name, String content) throws Exception {
    fileSystem.makeFile(new File("root/" + name + ".md"), content);
    return (MarkdownPage) root.getChildPage(name);
  }

  private static String define(String name, String value) {
    return """
      ```agnesse
      define %s
      %s
      ```
      """.formatted(name, value);
  }
}
