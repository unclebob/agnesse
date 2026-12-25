package agnesse.markdown;

import agnesse.wiki.PageData;
import agnesse.wiki.PageType;
import agnesse.wiki.WikiPageProperty;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * JSON object at the start of a Markdown page. The body is everything after
 * the object's closing brace, with one leading newline removed.
 */
public final class FrontMatter {
  private static final Set<String> KEYS = Set.of("type", "tags", "help", "prune", "user", "parallel");
  private static final List<String> TYPES = Arrays.stream(PageType.values()).map(PageType::frontMatter).toList();

  private final boolean present;
  private final String type;
  private final List<String> tags;
  private final String help;
  private final boolean prune;
  private final String user;
  private final boolean parallelUnset;
  private final boolean parallel;
  private final Integer cores;
  private final String body;
  private final String prefix;

  private FrontMatter(boolean present, String type, List<String> tags, String help, boolean prune, String user,
                      Parallel parallel, String body, String prefix) {
    this.present = present;
    this.type = type;
    this.tags = tags;
    this.help = help;
    this.prune = prune;
    this.user = user;
    this.parallelUnset = parallel.unset;
    this.parallel = parallel.enabled;
    this.cores = parallel.cores;
    this.body = body;
    this.prefix = prefix;
  }

  public static FrontMatter from(PageData data) {
    String content = data.getContent() == null ? "" : data.getContent();
    FrontMatter inBody = read(content);
    if (inBody.present()) {
      return inBody;
    }
    Parallel parallel = parallelFrom(data);
    return new FrontMatter(true, typeFrom(data), tagsFrom(data),
      data.getAttribute(WikiPageProperty.HELP),
      data.hasAttribute(WikiPageProperty.PRUNE),
      data.getAttribute(WikiPageProperty.LAST_MODIFYING_USER),
      parallel, content, "");
  }

  public static FrontMatter read(String text) {
    int start = indexOfObject(text);
    if (start < 0) {
      return absent(text);
    }
    int end = endOfObject(text, start);
    String rest = text.substring(end + 1);
    String prefix = text.substring(0, end + 1);
    if (rest.startsWith("\n")) {
      prefix = prefix + "\n";
      rest = rest.substring(1);
    }
    JSONObject json = object(text.substring(start, end + 1));
    Parallel parallel = parallelOf(json);
    return new FrontMatter(true, typeOf(json), tagsOf(json), helpOf(json), pruneOf(json), userOf(json),
      parallel, rest, prefix);
  }

  /** The JSON an editor submitted. Blank clears the front matter. Anything else must be an object. */
  public static FrontMatter readSubmitted(String submitted) {
    String json = submitted == null ? "" : submitted;
    if (json.isBlank()) {
      return absent("");
    }
    FrontMatter matter = read(json);
    if (!matter.present()) {
      throw new IllegalArgumentException("malformed JSON front matter");
    }
    return matter;
  }

  /**
   * Keep the file's front matter bytes when the submitted text is the text the editor showed.
   * Otherwise the JSON replaces type, tags, help, prune, and user.
   */
  public static void keepOrApply(PageData data, FrontMatter matter, String submitted, String pageName) {
    String json = submitted == null ? "" : submitted;
    if (!matter.present() || json.equals(objectText(data.getFrontMatterPrefix()))) {
      data.setPreserveFrontMatter(true);
      if (!matter.present()) {
        data.setFrontMatterPrefix("");
      }
      return;
    }
    apply(data, matter, pageName);
  }

  public static void apply(PageData data, FrontMatter matter, String pageName) {
    String type = matter.type() == null
      ? PageType.getPageTypeForPageName(pageName).frontMatter()
      : matter.type();
    PageType.applyTo(data.getProperties(), type);
    if (matter.tags().isEmpty()) {
      data.removeAttribute(WikiPageProperty.SUITES);
    } else {
      data.setAttribute(WikiPageProperty.SUITES, String.join(", ", matter.tags()));
    }
    data.setOrRemoveAttribute(WikiPageProperty.HELP, matter.help());
    if (matter.prune()) {
      data.setAttribute(WikiPageProperty.PRUNE);
    } else {
      data.removeAttribute(WikiPageProperty.PRUNE);
    }
    data.setOrRemoveAttribute(WikiPageProperty.LAST_MODIFYING_USER, matter.user());
    data.setOrRemoveAttribute(WikiPageProperty.PARALLEL, matter.parallelAttribute());
  }

  public static String defaultJson(String pageType) {
    return objectText(write(jsonType(pageType), List.of(), null, false, null, ""));
  }

  public static String objectText(String prefix) {
    if (prefix == null) {
      return "";
    }
    if (prefix.endsWith("\n")) {
      return prefix.substring(0, prefix.length() - 1);
    }
    return prefix;
  }

  private static String jsonType(String pageType) {
    try {
      return PageType.fromString(pageType).frontMatter();
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  public static String write(String type, List<String> tags, String help, boolean prune, String body) {
    return write(type, tags, help, prune, null, body);
  }

  public static String write(String type, List<String> tags, String help, boolean prune, String user, String body) {
    return write(type, tags, help, prune, user, null, body);
  }

  public static String write(String type, List<String> tags, String help, boolean prune, String user, String parallel, String body) {
    StringBuilder json = new StringBuilder();
    json.append("{\n");
    json.append("  \"type\": ").append(type == null ? "null" : JSONObject.quote(type)).append(",\n");
    json.append("  \"tags\": ").append(tagsJson(tags)).append(",\n");
    json.append("  \"help\": ").append(help == null ? "null" : JSONObject.quote(help)).append(",\n");
    json.append("  \"prune\": ").append(prune);
    if (user != null) {
      json.append(",\n  \"user\": ").append(JSONObject.quote(user));
    }
    if (parallel != null && !parallel.isBlank()) {
      json.append(",\n  \"parallel\": ").append(parallelJson(parallel));
    }
    json.append("\n");
    json.append("}\n");
    if (body != null) {
      json.append(body);
    }
    return json.toString();
  }

  public boolean present() {
    return present;
  }

  public String type() {
    return type;
  }

  public List<String> tags() {
    return tags;
  }

  public String help() {
    return help;
  }

  public boolean prune() {
    return prune;
  }

  public String user() {
    return user;
  }

  public boolean parallelUnset() {
    return parallelUnset;
  }

  public boolean parallel() {
    return parallel;
  }

  public Integer cores() {
    return cores;
  }

  public String parallelAttribute() {
    if (parallelUnset) {
      return null;
    }
    if (!parallel) {
      return "false";
    }
    return cores == null ? "true" : cores.toString();
  }

  public String body() {
    return body;
  }

  public String prefix() {
    return prefix;
  }

  static String typeFrom(PageData data) {
    return PageType.storedType(data);
  }

  public static List<String> tagList(String tags) {
    if (tags == null || tags.isBlank()) {
      return List.of();
    }
    return Arrays.stream(tags.split("\\s*,\\s*")).filter(tag -> !tag.isEmpty()).toList();
  }

  static List<String> tagsFrom(PageData data) {
    return tagList(data.getAttribute(WikiPageProperty.SUITES));
  }

  private static FrontMatter absent(String text) {
    return new FrontMatter(false, null, List.of(), null, false, null, Parallel.UNSET, text, "");
  }

  private static int indexOfObject(String text) {
    String trimmed = text.stripLeading();
    if (trimmed.isEmpty() || trimmed.charAt(0) != '{') {
      return -1;
    }
    return text.length() - trimmed.length();
  }

  private static int endOfObject(String text, int start) {
    Scan scan = new Scan();
    for (int i = start; i < text.length(); i++) {
      if (scan.closes(text.charAt(i))) {
        return i;
      }
    }
    throw new IllegalArgumentException("malformed JSON front matter");
  }

  private static final class Scan {
    private int depth;
    private boolean inString;
    private boolean escape;

    private boolean closes(char c) {
      if (inString) {
        scanString(c);
        return false;
      }
      return scanStructure(c);
    }

    private void scanString(char c) {
      if (escape) {
        escape = false;
      } else if (c == '\\') {
        escape = true;
      } else if (c == '"') {
        inString = false;
      }
    }

    private boolean scanStructure(char c) {
      if (c == '"') {
        inString = true;
        return false;
      }
      if (c == '{') {
        depth++;
        return false;
      }
      if (c == '}') {
        depth--;
        return depth == 0;
      }
      return false;
    }
  }

  private static JSONObject object(String json) {
    try {
      return new JSONObject(json);
    } catch (JSONException e) {
      throw new IllegalArgumentException("malformed JSON front matter");
    }
  }

  private static void knownKeys(JSONObject json) {
    for (String key : json.keySet()) {
      if (!KEYS.contains(key)) {
        throw new IllegalArgumentException("unknown front matter key \"" + key + "\"");
      }
    }
  }

  private static String typeOf(JSONObject json) {
    knownKeys(json);
    if (json.isNull("type")) {
      return null;
    }
    Object value = json.get("type");
    if (!(value instanceof String) || !TYPES.contains(value)) {
      throw new IllegalArgumentException("front matter type \"" + value + "\" is not " + String.join(", ", TYPES));
    }
    return (String) value;
  }

  private static List<String> tagsOf(JSONObject json) {
    if (json.isNull("tags")) {
      return List.of();
    }
    Object value = json.get("tags");
    if (!(value instanceof JSONArray)) {
      throw new IllegalArgumentException("front matter tags must be an array of strings");
    }
    JSONArray array = (JSONArray) value;
    List<String> tags = new ArrayList<>();
    for (int i = 0; i < array.length(); i++) {
      Object tag = array.get(i);
      if (!(tag instanceof String)) {
        throw new IllegalArgumentException("front matter tags must be an array of strings");
      }
      tags.add((String) tag);
    }
    return List.copyOf(tags);
  }

  private static String helpOf(JSONObject json) {
    return value(json, "help", String.class, null, "front matter help must be a string");
  }

  private static String userOf(JSONObject json) {
    return value(json, "user", String.class, null, "front matter user must be a string");
  }

  private static boolean pruneOf(JSONObject json) {
    return value(json, "prune", Boolean.class, false, "front matter prune must be a boolean");
  }

  private static Parallel parallelOf(JSONObject json) {
    if (json.isNull("parallel")) {
      return Parallel.UNSET;
    }
    Object found = json.get("parallel");
    if (found instanceof Boolean enabled) {
      return enabled ? Parallel.UNBOUNDED : Parallel.SEQUENTIAL;
    }
    if (found instanceof Number number) {
      int cores = coresOf(number);
      return Parallel.limited(cores);
    }
    throw new IllegalArgumentException("front matter parallel must be a boolean or a positive integer");
  }

  private static int coresOf(Number number) {
    double value = number.doubleValue();
    if (value != Math.rint(value) || value < 1 || value > Integer.MAX_VALUE) {
      throw new IllegalArgumentException("front matter parallel core limit must be a positive integer");
    }
    return (int) value;
  }

  private static Parallel parallelFrom(PageData data) {
    String stored = data.getAttribute(WikiPageProperty.PARALLEL);
    if (stored == null || stored.isBlank()) {
      return Parallel.UNSET;
    }
    if ("false".equals(stored)) {
      return Parallel.SEQUENTIAL;
    }
    if ("true".equals(stored)) {
      return Parallel.UNBOUNDED;
    }
    try {
      return Parallel.limited(coresOf(Integer.parseInt(stored)));
    } catch (IllegalArgumentException e) {
      return Parallel.UNSET;
    }
  }

  private static String parallelJson(String parallel) {
    if ("true".equals(parallel)) {
      return "true";
    }
    return parallel;
  }

  private record Parallel(boolean unset, boolean enabled, Integer cores) {
    static final Parallel UNSET = new Parallel(true, false, null);
    static final Parallel SEQUENTIAL = new Parallel(false, false, null);
    static final Parallel UNBOUNDED = new Parallel(false, true, null);

    static Parallel limited(int cores) {
      return new Parallel(false, true, cores);
    }
  }

  private static <T> T value(JSONObject json, String key, Class<T> type, T fallback, String message) {
    if (json.isNull(key)) {
      return fallback;
    }
    Object found = json.get(key);
    if (!type.isInstance(found)) {
      throw new IllegalArgumentException(message);
    }
    return type.cast(found);
  }

  private static String tagsJson(List<String> tags) {
    JSONArray array = new JSONArray();
    for (String tag : tags) {
      array.put(tag);
    }
    return array.toString();
  }
}
