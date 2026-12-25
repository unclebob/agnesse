package agnesse.testrunner.run;

import agnesse.wiki.PageType;
import agnesse.wiki.PathParser;
import agnesse.wiki.WikiPage;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Suite tree for one run: tests stay under the suite that owns them. */
public final class SuitePlan {
  private SuitePlan() {
  }

  public static Node build(WikiPage suite, List<WikiPage> pages) {
    Set<String> wanted = new LinkedHashSet<>();
    for (WikiPage page : pages) {
      wanted.add(path(page));
    }
    if (suite == null || PageType.fromWikiPage(suite) != PageType.SUITE) {
      List<Node> tests = new ArrayList<>();
      for (WikiPage page : pages) {
        tests.add(new TestNode(page));
      }
      return new SuiteNode(suite, SuiteParallelism.sequential(), tests);
    }
    return suiteNode(suite, pages, wanted);
  }

  private static SuiteNode suiteNode(WikiPage suite, List<WikiPage> pages, Set<String> wanted) {
    List<Node> children = new ArrayList<>();
    Set<String> placed = new LinkedHashSet<>();
    for (WikiPage child : suite.getChildren()) {
      if (PageType.fromWikiPage(child) == PageType.SUITE) {
        List<WikiPage> nested = under(child, pages);
        if (!nested.isEmpty()) {
          children.add(suiteNode(child, nested, wanted));
          for (WikiPage page : nested) {
            placed.add(path(page));
          }
        }
      } else if (wanted.contains(path(child))) {
        children.add(new TestNode(child));
        placed.add(path(child));
      }
    }
    for (WikiPage page : pages) {
      String candidate = path(page);
      if (!placed.contains(candidate)) {
        children.add(new TestNode(page));
        placed.add(candidate);
      }
    }
    return new SuiteNode(suite, SuiteParallelism.from(suite), children);
  }

  private static List<WikiPage> under(WikiPage suite, List<WikiPage> pages) {
    String prefix = path(suite) + ".";
    List<WikiPage> nested = new ArrayList<>();
    for (WikiPage page : pages) {
      String candidate = path(page);
      if (candidate.equals(path(suite)) || candidate.startsWith(prefix)) {
        nested.add(page);
      }
    }
    return nested;
  }

  private static String path(WikiPage page) {
    return PathParser.render(page.getFullPath());
  }

  public sealed interface Node permits SuiteNode, TestNode {
    List<WikiPage> pages();
  }

  public record SuiteNode(WikiPage page, SuiteParallelism mode, List<Node> children) implements Node {
    @Override
    public List<WikiPage> pages() {
      List<WikiPage> pages = new ArrayList<>();
      for (Node child : children) {
        pages.addAll(child.pages());
      }
      return pages;
    }
  }

  public record TestNode(WikiPage page) implements Node {
    @Override
    public List<WikiPage> pages() {
      return List.of(page);
    }
  }
}
