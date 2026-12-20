package agnesse.markdown;

import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Defines and includes on one page body. The CommonMark parse is kept by
 * content so a later lookup of the same text does not parse again.
 */
final class MarkdownDefinitions {
  private static final ConcurrentHashMap<String, Parsed> PARSED = new ConcurrentHashMap<>();
  private static final ThreadLocal<Parser> PARSER = ThreadLocal.withInitial(() -> Parser.builder().build());

  private MarkdownDefinitions() {
  }

  static Parsed of(String content) {
    String text = content == null ? "" : content;
    return PARSED.computeIfAbsent(text, MarkdownDefinitions::parse);
  }

  private static Parsed parse(String content) {
    Map<String, String> defines = new LinkedHashMap<>();
    List<String> includes = new ArrayList<>();
    Node document = PARSER.get().parse(content);
    collectDefines(document, defines);
    collectIncludes(document, includes);
    for (String line : content.split("\n")) {
      String trimmed = line.trim();
      rememberBangDefine(defines, trimmed);
      if (trimmed.startsWith("!include ")) {
        includes.add(trimmed.substring("!include ".length()).trim());
      }
    }
    return new Parsed(defines, includes);
  }

  private static void collectDefines(Node node, Map<String, String> values) {
    if (node instanceof FencedCodeBlock code && "agnesse".equals(code.getInfo())) {
      rememberDefine(values, code.getLiteral());
    }
    Node child = node.getFirstChild();
    while (child != null) {
      collectDefines(child, values);
      child = child.getNext();
    }
  }

  private static void collectIncludes(Node node, List<String> names) {
    if (node instanceof FencedCodeBlock code && "agnesse".equals(code.getInfo())) {
      rememberInclude(names, code.getLiteral());
    }
    Node child = node.getFirstChild();
    while (child != null) {
      collectIncludes(child, names);
      child = child.getNext();
    }
  }

  private static void rememberDefine(Map<String, String> values, String literal) {
    try {
      AgNesseBlock block = AgNesseBlock.parse(literal);
      if (!"define".equals(block.command())) {
        return;
      }
      String[] parts = block.argument().trim().split("[ \\n]", 2);
      values.put(parts[0].trim(), parts.length < 2 ? "" : parts[1].trim());
    } catch (IllegalArgumentException ignored) {
      // An unknown block does not define a variable.
    }
  }

  private static void rememberInclude(List<String> names, String literal) {
    try {
      AgNesseBlock block = AgNesseBlock.parse(literal);
      if ("include".equals(block.command())) {
        names.add(block.argument().trim().split("[ \\n]", 2)[0].trim());
      }
    } catch (IllegalArgumentException ignored) {
      // An unknown block is not an include.
    }
  }

  private static void rememberBangDefine(Map<String, String> values, String line) {
    if (!line.startsWith("!define ")) {
      return;
    }
    String[] parts = line.substring("!define ".length()).trim().split(" ", 2);
    String value = parts.length < 2 ? "" : unwrapDefined(parts[1].trim());
    values.putIfAbsent(parts[0], value);
  }

  private static String unwrapDefined(String value) {
    if (wrapped(value, '{', '}') || wrapped(value, '(', ')')) {
      return value.substring(1, value.length() - 1);
    }
    return value;
  }

  private static boolean wrapped(String value, char open, char close) {
    return value.length() >= 2 && value.charAt(0) == open && value.charAt(value.length() - 1) == close;
  }

  record Parsed(Map<String, String> defines, List<String> includes) {
    Parsed {
      defines = Collections.unmodifiableMap(new LinkedHashMap<>(defines));
      includes = List.copyOf(includes);
    }
  }
}
