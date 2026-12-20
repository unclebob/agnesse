package agnesse.testsystems.slim;

import agnesse.markdown.AgNesseBlock;
import agnesse.markdown.MarkdownFences;
import agnesse.markdown.MarkdownPage;
import agnesse.testrunner.WikiTestPage;
import agnesse.wiki.PathParser;
import agnesse.wiki.WikiPage;
import agnesse.wiki.WikiPagePath;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The Slim documents of one test, each parsed on its own. An unclosed fence
 * in one document is an error on that document. It does not hide the tables
 * of the next document, so TearDown still runs.
 */
public final class SlimSources {
  public static final class Item {
    final MarkdownTable table;
    final String alias;
    final String target;
    final String error;

    private Item(MarkdownTable table, String alias, String target, String error) {
      this.table = table;
      this.alias = alias;
      this.target = target;
      this.error = error;
    }

    static Item table(MarkdownTable table) {
      return new Item(table, null, null, null);
    }

    static Item alias(String alias, String target) {
      return new Item(null, alias, target, null);
    }

    static Item error(String error) {
      return new Item(null, null, null, error);
    }

    public String alias() {
      return alias;
    }

    public String target() {
      return target;
    }
  }

  private static final int DOCUMENT_CACHE_SIZE = 256;
  private static final Map<String, Document> DOCUMENTS = Collections.synchronizedMap(
    new LinkedHashMap<>(16, 0.75f, true) {
      @Override
      protected boolean removeEldestEntry(Map.Entry<String, Document> eldest) {
        return size() > DOCUMENT_CACHE_SIZE;
      }
    });

  private final List<Item> items = new ArrayList<>();

  private SlimSources() {
  }

  public static SlimSources collect(WikiTestPage test) {
    SlimSources sources = new SlimSources();
    WikiPage context = test.getSourcePage();
    Set<String> seen = new HashSet<>();
    for (WikiPage library : test.getScenarioLibraries()) {
      sources.addPage(library, context, false, seen);
    }
    for (WikiPage setUp : test.getSetUps()) {
      sources.addPage(setUp, context, false, seen);
    }
    sources.addPage(context, context, false, seen);
    for (WikiPage tearDown : test.getTearDowns()) {
      sources.addPage(tearDown, context, true, seen);
    }
    return sources;
  }

  public List<Item> items() {
    return items;
  }

  public List<MarkdownTable> tables() {
    return items.stream().map(item -> item.table).filter(table -> table != null).toList();
  }

  public List<String> errors() {
    return items.stream().map(item -> item.error).filter(error -> error != null).toList();
  }

  private void addPage(WikiPage page, WikiPage context, boolean tearDown, Set<String> seen) {
    if (!(page instanceof MarkdownPage markdown)) {
      return;
    }
    String id = PathParser.render(page.getFullPath());
    if (!seen.add(id)) {
      return;
    }
    try {
      read(markdown, context, tearDown, seen);
    } finally {
      seen.remove(id);
    }
  }

  private void read(MarkdownPage page, WikiPage context, boolean tearDown, Set<String> seen) {
    String expanded = page.expandedForSlim(context);
    Document document = document(expanded);
    replay(document, page, context, tearDown, seen);
  }

  private void replay(Document document, MarkdownPage page, WikiPage context, boolean tearDown, Set<String> seen) {
    String origin = page.getName();
    String originPath = PathParser.render(page.getFullPath());
    for (Step step : document.steps) {
      if (step.table != null) {
        MarkdownTable table = step.table.copy();
        table.setTearDown(tearDown);
        table.setOrigin(origin);
        table.setOriginPath(originPath);
        items.add(Item.table(table));
      } else if (step.alias != null) {
        items.add(Item.alias(step.alias, step.target));
      } else if (step.include != null) {
        include(page, step.include, context, tearDown, seen);
      } else if (step.error != null) {
        items.add(Item.error(step.error.replace("{page}", origin)));
      }
    }
  }

  private static Document document(String expanded) {
    synchronized (DOCUMENTS) {
      Document cached = DOCUMENTS.get(expanded);
      if (cached != null) {
        return cached;
      }
      Document parsed = parse(expanded);
      DOCUMENTS.put(expanded, parsed);
      return parsed;
    }
  }

  private static Document parse(String expanded) {
    Document document = new Document();
    StringBuilder buffer = new StringBuilder();
    StringBuilder fenceBody = new StringBuilder();
    String info = "";
    MarkdownFences fence = new MarkdownFences();
    for (String line : expanded.split("\n")) {
      boolean wasInside = fence.inside();
      if (fence.boundary(line)) {
        if (!wasInside) {
          flush(document, buffer);
          info = fenceInfo(line);
          fenceBody = new StringBuilder();
        } else {
          includeOrSkip(document, info, fenceBody.toString());
        }
        continue;
      }
      if (fence.inside()) {
        fenceBody.append(line).append('\n');
      } else {
        buffer.append(line).append('\n');
      }
    }
    flush(document, buffer);
    if (fence.inside()) {
      document.steps.add(Step.error("Unclosed code fence on {page}"));
    }
    return document;
  }

  private static void includeOrSkip(Document document, String info, String body) {
    if (!info.startsWith("agnesse")) {
      return;
    }
    try {
      AgNesseBlock block = AgNesseBlock.parse(body);
      if ("alias".equals(block.command())) {
        rememberAlias(document, block.argument());
        return;
      }
      if ("include".equals(block.command()) || "scenarios".equals(block.command())) {
        document.steps.add(Step.include(block.argument()));
      }
    } catch (IllegalArgumentException ignored) {
      // An unknown command is not a document of tables.
    }
  }

  private void include(MarkdownPage page, String argument, WikiPage context, boolean tearDown, Set<String> seen) {
    WikiPagePath path = PathParser.parse(argument.trim().split("\\s+")[0]);
    if (path == null) {
      return;
    }
    WikiPage included = page.getPageCrawler().getSiblingPage(path);
    if (included instanceof MarkdownPage markdown) {
      addPage(markdown, context, tearDown, seen);
    }
  }

  private static void rememberAlias(Document document, String argument) {
    String[] parts = argument.split("\n", 2);
    if (parts.length < 2) {
      return;
    }
    String alias = parts[0].trim();
    String target = parts[1].trim();
    if (alias.isEmpty() || target.isEmpty()) {
      return;
    }
    document.steps.add(Step.alias(alias, target));
  }

  private static void flush(Document document, StringBuilder buffer) {
    for (MarkdownTable table : new MarkdownTableScanner(buffer.toString())) {
      document.steps.add(Step.table(table));
    }
    buffer.setLength(0);
  }

  private static String fenceInfo(String line) {
    return line.trim().replaceFirst("^`+", "").trim();
  }

  private static final class Document {
    private final List<Step> steps = new ArrayList<>();
  }

  private static final class Step {
    private final MarkdownTable table;
    private final String alias;
    private final String target;
    private final String include;
    private final String error;

    private Step(MarkdownTable table, String alias, String target, String include, String error) {
      this.table = table;
      this.alias = alias;
      this.target = target;
      this.include = include;
      this.error = error;
    }

    static Step table(MarkdownTable table) {
      return new Step(table, null, null, null, null);
    }

    static Step alias(String alias, String target) {
      return new Step(null, alias, target, null, null);
    }

    static Step include(String argument) {
      return new Step(null, null, null, argument, null);
    }

    static Step error(String error) {
      return new Step(null, null, null, null, error);
    }
  }
}
