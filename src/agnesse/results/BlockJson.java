package agnesse.results;

import agnesse.testsystems.slim.MarkdownTable;
import agnesse.testsystems.slim.results.CellRecord;
import agnesse.testsystems.slim.results.SlimFailure;
import org.json.JSONArray;
import org.json.JSONObject;

/** One Slim table, as the checkpoint-6 cell model, with 1-based coordinates. */
public final class BlockJson {
  private BlockJson() {
  }

  public static JSONObject from(MarkdownTable table) {
    JSONArray rows = new JSONArray();
    Outcome outcome = new Outcome();
    for (int row = 0; row < table.getRowCount(); row++) {
      rows.put(rowJson(table, row, outcome));
    }
    return new JSONObject()
      .put("name", nameOf(table))
      .put("status", outcome.status())
      .put("counts", outcome.counts())
      .put("rows", rows);
  }

  private static String nameOf(MarkdownTable table) {
    if (table.getRowCount() == 0 || table.getColumnCountInRow(0) == 0) {
      return "";
    }
    return table.originalCell(0, 0);
  }

  private static JSONObject rowJson(MarkdownTable table, int row, Outcome outcome) {
    JSONArray cells = new JSONArray();
    int column = 0;
    for (; column < table.getColumnCountInRow(row); column++) {
      CellRecord record = table.cellRecord(row, column);
      outcome.note(record);
      cells.put(cellJson(record, keptText(table, column, row), row + 1, column + 1));
    }
    for (int note = 0; note < table.notesOn(row); note++) {
      CellRecord record = table.noteRecord(row, note);
      outcome.note(record);
      String words = table.noteWords(row, note);
      cells.put(cellJson(record, words.isEmpty() ? null : words, row + 1, column + note + 1));
    }
    JSONObject recorded = new JSONObject().put("cells", cells);
    JSONArray nested = nested(table, row);
    if (nested.length() > 0) {
      recorded.put("scenario", new JSONObject().put("status", scenarioStatus(nested)).put("blocks", nested));
    }
    return recorded;
  }

  private static JSONArray nested(MarkdownTable table, int row) {
    JSONArray blocks = new JSONArray();
    for (MarkdownTable child : table.children(row)) {
      blocks.put(from(child));
    }
    return blocks;
  }

  /** Green when every nested assertion passed, red when one failed, orange on an error. */
  static Object scenarioStatus(JSONArray blocks) {
    Marks marks = new Marks();
    marks.read(blocks);
    return marks.status();
  }

  private static final class Marks {
    private boolean assertion;
    private boolean failed;
    private boolean erred;

    private void read(JSONArray blocks) {
      for (int i = 0; i < blocks.length(); i++) {
        readBlock(blocks.getJSONObject(i));
      }
    }

    private void readBlock(JSONObject block) {
      JSONArray rows = block.getJSONArray("rows");
      for (int row = 0; row < rows.length(); row++) {
        readRow(rows.getJSONObject(row));
      }
    }

    private void readRow(JSONObject row) {
      JSONArray cells = row.optJSONArray("cells");
      if (cells != null) {
        for (int column = 0; column < cells.length(); column++) {
          note(cells.getJSONObject(column));
        }
      }
      JSONObject scenario = row.optJSONObject("scenario");
      if (scenario != null) {
        read(scenario.optJSONArray("blocks"));
      }
    }

    private void note(JSONObject cell) {
      String status = cell.optString("status", "");
      if ("error".equals(status) || erred(cell)) {
        erred = true;
        assertion = true;
        return;
      }
      if ("fail".equals(status)) {
        failed = true;
        assertion = true;
        return;
      }
      if ("pass".equals(status) || "ignore".equals(status)) {
        assertion = true;
      }
    }

    private static boolean erred(JSONObject cell) {
      return cell.has("error") && !cell.isNull("error") && cell.get("error") instanceof JSONObject;
    }

    private Object status() {
      if (erred) {
        return "error";
      }
      if (failed) {
        return "fail";
      }
      if (assertion) {
        return "pass";
      }
      return JSONObject.NULL;
    }
  }

  private static Object jsonStatus(CellRecord record) {
    if (record.status() == null) {
      return JSONObject.NULL;
    }
    if ("symbol".equals(record.status())) {
      return "symbol";
    }
    if (!record.assertion() && "pass".equals(record.status())) {
      return JSONObject.NULL;
    }
    return record.status();
  }

  static JSONObject cellJson(CellRecord record, String original, int row, int column) {
    JSONObject cell = new JSONObject();
    cell.put("row", row);
    cell.put("column", column);
    cell.put("status", jsonStatus(record));
    put(cell, "actual", record.actual());
    put(cell, "expected", record.expected());
    put(cell, "symbol", record.symbol());
    put(cell, "value", shownValue(record, original));
    cell.put("error", record.failure() == null ? JSONObject.NULL : errorJson(record.failure()));
    return cell;
  }

  public static JSONObject errorJson(SlimFailure failure) {
    JSONObject error = new JSONObject();
    error.put("kind", failure.kind().name());
    error.put("type", failure.type() == null ? "" : failure.type());
    error.put("message", failure.sentence());
    error.put("stackTrace", failure.stack());
    error.put("page", json(failure.page()));
    error.put("block", json(failure.block()));
    error.put("row", failure.row() == null ? JSONObject.NULL : failure.row());
    error.put("cell", failure.cell() == null ? JSONObject.NULL : failure.cell());
    return error;
  }

  /** Every cell keeps the words written on the page, unless a result replaces them. */
  private static String keptText(MarkdownTable table, int column, int row) {
    String original = table.originalCell(column, row);
    if (original.isEmpty()) {
      return null;
    }
    return original;
  }

  /** A result keeps its actual text. A kept cell that was never written keeps its words. */
  private static String shownValue(CellRecord record, String original) {
    if (record.symbol() != null && record.symbol().startsWith("SECRET_")) {
      return "*****";
    }
    if (record.value() != null || record.actual() != null || record.symbol() != null) {
      return record.value();
    }
    return original;
  }

  private static void put(JSONObject cell, String name, String value) {
    cell.put(name, value == null ? JSONObject.NULL : value);
  }

  private static Object json(String value) {
    return value == null ? JSONObject.NULL : value;
  }

  /** Assertion totals for one table, plus whether the table itself failed. */
  private static final class Outcome {
    private int right;
    private int wrong;
    private int ignored;
    private int exceptions;
    private boolean trouble;

    private void note(CellRecord record) {
      if (record.assertion()) {
        count(record.status());
      } else if (record.trouble()) {
        trouble = true;
      }
    }

    private void count(String status) {
      if ("pass".equals(status)) right++;
      else if ("fail".equals(status)) wrong++;
      else if ("ignore".equals(status)) ignored++;
      else if ("error".equals(status)) exceptions++;
    }

    private JSONObject counts() {
      return new JSONObject().put("right", right).put("wrong", wrong).put("ignored", ignored).put("exceptions", exceptions);
    }

    private Object status() {
      if (emptyTrouble()) {
        return "table-failure";
      }
      return countedStatus();
    }

    private boolean emptyTrouble() {
      return trouble && right == 0 && wrong == 0 && ignored == 0 && exceptions == 0;
    }

    private Object countedStatus() {
      if (exceptions > 0) return "error";
      if (wrong > 0) return "fail";
      if (right > 0) return "pass";
      if (ignored > 0) return "ignore";
      return JSONObject.NULL;
    }
  }
}
