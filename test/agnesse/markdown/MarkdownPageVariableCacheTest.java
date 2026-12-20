package agnesse.markdown;

import agnesse.wiki.PageData;
import agnesse.wiki.SystemVariableSource;
import agnesse.wiki.WikiPage;
import agnesse.wiki.fs.FileSystem;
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
  public void rewritingAPageToTheSameLengthIsVisibleOnTheSameInstance() throws Exception {
    MarkdownPage notes = page("Notes", define("COLOR", "blue"));
    assertEquals("blue", notes.getVariable("COLOR"));

    fileSystem.makeFile(new File("root/Notes.md"), define("COLOR", "gold"));

    assertEquals("gold", notes.getVariable("COLOR"));
  }

  @Test
  public void deletingThePageFileClearsDefinesOnTheSameInstance() throws Exception {
    MarkdownPage notes = page("Notes", define("COLOR", "blue"));
    assertEquals("blue", notes.getVariable("COLOR"));

    fileSystem.delete(new File("root/Notes.md"));

    assertNull(notes.getVariable("COLOR"));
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

    fileSystem.makeFile(new File("root/Helper.md"), define("FROM", "six"));

    assertEquals("six", notes.getVariable("FROM"));
  }

  @Test
  public void deletingAnIncludedPageClearsItsDefine() throws Exception {
    fileSystem.makeFile(new File("root/Helper.md"), define("FROM", "one"));
    WikiPage notes = page("Notes", """
      ```agnesse
      include Helper
      ```
      """);
    assertEquals("one", notes.getVariable("FROM"));

    fileSystem.delete(new File("root/Helper.md"));

    assertNull(notes.getVariable("FROM"));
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
  public void aLongerRewriteIsVisibleWhenTheTimestampDoesNotChange() throws Exception {
    FrozenTimeFileSystem frozen = new FrozenTimeFileSystem();
    frozen.makeFile(new File("root/_root.md"), "");
    frozen.makeFile(new File("root/Notes.md"), define("COLOR", "blue"));
    MarkdownPage notes = (MarkdownPage) new FileSystemPageFactory(frozen, new WikiFiles(frozen))
      .makePage(new File("root"), "root", null, new SystemVariableSource())
      .getChildPage("Notes");
    assertEquals("blue", notes.getVariable("COLOR"));

    frozen.makeFile(new File("root/Notes.md"), define("COLOR", "green"));

    assertEquals("green", notes.getVariable("COLOR"));
  }

  @Test
  public void aLongerIncludedRewriteIsVisibleWhenTheTimestampDoesNotChange() throws Exception {
    FrozenTimeFileSystem frozen = new FrozenTimeFileSystem();
    frozen.makeFile(new File("root/_root.md"), "");
    frozen.makeFile(new File("root/Helper.md"), define("FROM", "one"));
    frozen.makeFile(new File("root/Notes.md"), """
      ```agnesse
      include Helper
      ```
      """);
    WikiPage notes = new FileSystemPageFactory(frozen, new WikiFiles(frozen))
      .makePage(new File("root"), "root", null, new SystemVariableSource())
      .getChildPage("Notes");
    assertEquals("one", notes.getVariable("FROM"));

    frozen.makeFile(new File("root/Helper.md"), define("FROM", "twelve"));

    assertEquals("twelve", notes.getVariable("FROM"));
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

  private static final class FrozenTimeFileSystem implements FileSystem {
    private final MemoryFileSystem inner = new MemoryFileSystem();

    @Override public void makeFile(File file, String content) { inner.makeFile(file, content); }
    @Override public void makeFile(File file, java.io.InputStream content) throws java.io.IOException { inner.makeFile(file, content); }
    @Override public void makeDirectory(File path) { inner.makeDirectory(path); }
    @Override public boolean exists(File file) { return inner.exists(file); }
    @Override public String[] list(File path) { return inner.list(path); }
    @Override public String getContent(File file) { return inner.getContent(file); }
    @Override public java.io.InputStream getInputStream(File file) throws java.io.IOException { return inner.getInputStream(file); }
    @Override public void delete(File path) { inner.delete(path); }
    @Override public long lastModified(File file) { return 1L; }
    @Override public long length(File file) { return inner.length(file); }
    @Override public void rename(File file, File originalFile) { inner.rename(file, originalFile); }
    @Override public boolean isDirectory(File file) { return inner.isDirectory(file); }
  }
}
