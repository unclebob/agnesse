package agnesse.html;

/**
 * A Slim symbol drawn in a result cell. The cell shows the name written on
 * the page. The value is the hover text.
 */
public final class SymbolHtml {
  private SymbolHtml() {
  }

  public static String assigned(String name, String value, String written) {
    return span(spelling(name, written), shown(name, value));
  }

  public static String text(String raw) {
    if (raw == null || raw.isEmpty()) {
      return "";
    }
    StringBuilder html = new StringBuilder();
    int cursor = 0;
    while (cursor != raw.length()) {
      int dollar = raw.indexOf('$', cursor);
      if (dollar == -1) {
        html.append(escapeText(raw.substring(cursor)));
        break;
      }
      int next = take(html, raw, dollar, cursor);
      if (next == -1) {
        html.append(escapeText(raw.substring(cursor, dollar + 1)));
        cursor = dollar + 1;
      } else {
        cursor = next;
      }
    }
    return html.toString();
  }

  private static int take(StringBuilder html, String raw, int dollar, int cursor) {
    Name named = readName(raw, dollar + 1);
    if (named == null) {
      return -1;
    }
    Integer bracket = arrowAt(raw, named.end);
    if (bracket == null) {
      return -1;
    }
    Integer close = closeBracket(raw, bracket);
    if (close == null) {
      return -1;
    }
    html.append(escapeText(raw.substring(cursor, dollar)));
    html.append(span(named.visible(), shown(named.name, raw.substring(bracket + 1, close))));
    return close + 1;
  }

  private static String spelling(String name, String written) {
    String token = "$" + name;
    String trimmed = written == null ? "" : written.trim();
    if (trimmed.equals(token) || assigns(trimmed, token)) {
      return trimmed;
    }
    return token;
  }

  private static boolean assigns(String trimmed, String token) {
    if (!trimmed.startsWith(token)) {
      return false;
    }
    return trimmed.substring(token.length()).trim().equals("=");
  }

  private static String shown(String name, String value) {
    if (name.startsWith("SECRET_")) {
      return "*****";
    }
    return value == null ? "" : value;
  }

  private static String span(String visible, String value) {
    return "<span class=\"symbol\" title=\"" + escapeAttr(value) + "\">" + escapeText(visible) + "</span>";
  }

  private static Name readName(String raw, int start) {
    if (start == raw.length()) {
      return null;
    }
    if (raw.charAt(start) == '`') {
      return quotedName(raw, start);
    }
    return plainName(raw, start);
  }

  private static Name quotedName(String raw, int start) {
    int end = raw.indexOf('`', start + 1);
    if (String.valueOf(end).equals("-1")) {
      return null;
    }
    String name = raw.substring(start + 1, end);
    if (name.isEmpty()) {
      return null;
    }
    return new Name(name, end + 1, true);
  }

  private static Name plainName(String raw, int start) {
    if (start == raw.length() || !letter(raw.charAt(start))) {
      return null;
    }
    int end = start;
    while (end != raw.length() && nameChar(raw.charAt(end))) {
      end++;
    }
    return new Name(raw.substring(start, end), end, false);
  }

  private static Integer arrowAt(String raw, int at) {
    String arrow = raw.substring(at, Math.min(raw.length(), at + 3));
    if (arrow.equals("<-[") || arrow.equals("->[")) {
      return at + 2;
    }
    return null;
  }

  private static Integer closeBracket(String raw, int open) {
    int depth = 1;
    int i = open + 1;
    while (i != raw.length()) {
      depth = depth + bracket(raw.charAt(i));
      if (depth == 0) {
        return i;
      }
      i++;
    }
    return null;
  }

  private static int bracket(char c) {
    if (c == '[') {
      return 1;
    }
    if (c == ']') {
      return -1;
    }
    return 0;
  }

  private static boolean nameChar(char c) {
    return letter(c) || digit(c) || c == '_';
  }

  private static boolean letter(char c) {
    return Character.isLetter(c);
  }

  private static boolean digit(char c) {
    return c >= '0' && c <= '9';
  }

  private static String escapeText(String value) {
    return HtmlUtil.escapeHTML(value);
  }

  private static String escapeAttr(String value) {
    return escapeText(value).replace("\"", "&quot;").replace("\r", "&#13;").replace("\n", "&#10;");
  }

  private static final class Name {
    private final String name;
    private final int end;
    private final boolean quoted;

    private Name(String name, int end, boolean quoted) {
      this.name = name;
      this.end = end;
      this.quoted = quoted;
    }

    private String visible() {
      if (quoted) {
        return "$`" + name + "`";
      }
      return "$" + name;
    }
  }
}
