package agnesse.results;

import agnesse.testsystems.TestSummary;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static net.javacrumbs.jsonunit.JsonAssert.assertJsonEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RunDocumentTest {

  @Test
  public void theDocumentIsTheReductionOfTheEvents() throws Exception {
    List<JSONObject> events = List.of(
      new JSONObject().put("event", "page-started").put("path", "Suite.One"),
      new JSONObject().put("event", "table-done").put("path", "Suite.One").put("block",
        new JSONObject().put("name", "script").put("status", "pass")
          .put("counts", new JSONObject().put("right", 1).put("wrong", 0).put("ignored", 0).put("exceptions", 0))
          .put("rows", new JSONArray().put(new JSONObject().put("cells", new JSONArray().put(
            new JSONObject().put("row", 2).put("column", 1).put("status", "pass")))))),
      new JSONObject().put("event", "page-done").put("path", "Suite.One")
        .put("counts", RunDocument.countsJson(new TestSummary(1, 0, 0, 0)))
        .put("durationMillis", 5).put("status", "pass"),
      new JSONObject().put("event", "page-started").put("path", "Suite.Empty"),
      new JSONObject().put("event", "page-done").put("path", "Suite.Empty")
        .put("counts", RunDocument.countsJson(new TestSummary()))
        .put("durationMillis", 1).put("status", "empty"),
      new JSONObject().put("event", "server").put("server", new JSONObject()
        .put("name", "slim").put("command", "java").put("exitCode", 0)
        .put("stdout", "").put("stderr", "").put("exceptions", new JSONArray())
        .put("launchFailure", JSONObject.NULL))
    );

    JSONObject document = RunDocument.reduce(events, "run-1", "Suite", "2026-11-14T00:00:00Z", 12);
    String golden = Files.readString(Path.of("test/agnesse/results/golden-run.json"));
    assertJsonEquals(golden, document.toString());
    assertEquals(1, document.getInt("schemaVersion"));
    assertEquals("?responder=stoptest&id=run-1", document.getJSONObject("run").getString("stoptest"));
    assertEquals(List.of("Suite.Empty"), RunDocument.failedPages(document));
    assertEquals("pass", document.getJSONObject("run").getJSONArray("pages").getJSONObject(0).getString("status"));
    assertTrue(document.getJSONObject("run").getJSONArray("servers").getJSONObject(0).getString("command").contains("java"));
  }

  @Test
  public void junitXmlMarksAnEmptyPageAsAFailure() {
    JSONObject document = RunDocument.reduce(List.of(
      new JSONObject().put("event", "page-done").put("path", "Demo")
        .put("counts", RunDocument.countsJson(new TestSummary()))
        .put("durationMillis", 0).put("status", "empty")
    ), "id", "DemoSuite", "start", 40);
    String xml = JunitXmlWriter.xml(document);
    assertTrue(xml.contains("name=\"DemoSuite\""));
    assertTrue(xml.contains("time=\"0.040\""));
    assertTrue(xml.contains("failures=\"1\""));
    assertTrue(xml.contains("time=\"0.000\""));
    assertTrue(xml.contains("Page executed no assertions"));
  }

  @Test
  public void junitXmlQuotesExpectedAndActual() {
    JSONObject cell = new JSONObject()
      .put("row", 2).put("column", 4).put("status", "fail")
      .put("expected", "ok").put("actual", "bad").put("error", JSONObject.NULL);
    JSONObject block = new JSONObject().put("name", "script").put("status", "fail")
      .put("counts", new JSONObject().put("right", 0).put("wrong", 1).put("ignored", 0).put("exceptions", 0))
      .put("rows", new JSONArray().put(new JSONObject().put("cells", new JSONArray().put(cell))));
    JSONObject document = RunDocument.reduce(List.of(
      new JSONObject().put("event", "table-done").put("path", "Demo.Fail").put("block", block),
      new JSONObject().put("event", "page-done").put("path", "Demo.Fail")
        .put("counts", RunDocument.countsJson(new TestSummary(0, 1, 0, 0)))
        .put("durationMillis", 1500).put("status", "fail")
    ), "1", "Demo", "start", 1500);
    String xml = JunitXmlWriter.xml(document);
    assertTrue(xml, xml.contains("time=\"1.500\""));
    assertTrue(xml, xml.contains("expected [ok]"));
    assertTrue(xml, xml.contains("actual [bad]"));
    assertTrue(xml, xml.contains("<failure message=\"script row 2 column 4 expected [ok] actual [bad]\">"));
  }

  @Test
  public void junitXmlIncludesTheExceptionMessage() {
    JSONObject error = new JSONObject().put("kind", "EXCEPTION").put("type", "java.lang.RuntimeException")
      .put("message", "boom").put("stackTrace", "at Demo.main");
    JSONObject cell = new JSONObject().put("row", 1).put("column", 1).put("status", "error").put("error", error);
    JSONObject block = new JSONObject().put("name", "script").put("status", "error")
      .put("counts", new JSONObject().put("right", 0).put("wrong", 0).put("ignored", 0).put("exceptions", 1))
      .put("rows", new JSONArray().put(new JSONObject().put("cells", new JSONArray().put(cell))));
    JSONObject document = RunDocument.reduce(List.of(
      new JSONObject().put("event", "table-done").put("path", "Demo.Boom").put("block", block),
      new JSONObject().put("event", "page-done").put("path", "Demo.Boom")
        .put("counts", RunDocument.countsJson(new TestSummary(0, 0, 0, 1)))
        .put("durationMillis", 10).put("status", "error")
    ), "1", "Demo", "start", 10);
    String xml = JunitXmlWriter.xml(document);
    assertTrue(xml, xml.contains("errors=\"1\""));
    assertTrue(xml, xml.contains("boom"));
  }

  @Test
  public void aTableFailureIsAnErrorAndAnAssertionFailureIsAFailure() {
    JSONObject broken = new JSONObject().put("name", "NoSuchFixture").put("status", "table-failure")
      .put("counts", new JSONObject().put("right", 0).put("wrong", 0).put("ignored", 0).put("exceptions", 0))
      .put("rows", new JSONArray().put(new JSONObject().put("cells", new JSONArray().put(
        new JSONObject().put("row", 1).put("column", 1).put("status", JSONObject.NULL)))));
    JSONObject compared = new JSONObject().put("name", "script").put("status", "fail")
      .put("counts", new JSONObject().put("right", 1).put("wrong", 1).put("ignored", 0).put("exceptions", 0))
      .put("rows", new JSONArray().put(new JSONObject().put("cells", new JSONArray()
        .put(new JSONObject().put("row", 2).put("column", 4).put("status", "pass").put("expected", "ok").put("actual", "ok"))
        .put(new JSONObject().put("row", 3).put("column", 4).put("status", "fail").put("expected", "bad").put("actual", "ok")))));
    JSONObject document = RunDocument.reduce(List.of(
      new JSONObject().put("event", "table-done").put("path", "Demo.Both").put("block", compared),
      new JSONObject().put("event", "table-done").put("path", "Demo.Both").put("block", broken),
      new JSONObject().put("event", "page-done").put("path", "Demo.Both")
        .put("counts", RunDocument.countsJson(new TestSummary())).put("durationMillis", 5).put("status", "pass")
    ), "1", "Demo", "start", 5);
    JSONObject page = document.getJSONObject("run").getJSONArray("pages").getJSONObject(0);
    assertEquals(1, page.getJSONObject("counts").getInt("right"));
    assertEquals(1, page.getJSONObject("counts").getInt("wrong"));
    assertEquals(1, page.getJSONObject("counts").getInt("tableFailures"));
    assertEquals("fail", page.getString("status"));
    String xml = JunitXmlWriter.xml(document);
    assertTrue(xml, xml.contains("<failure message=\"script row 3 column 4 expected [bad] actual [ok]\">"));
    assertTrue(xml, xml.contains("<error message=\"table failure NoSuchFixture\">"));
  }

  @Test
  public void aKilledMutantIsNotAFailedPageAndASurvivingMutantIs() {
    JSONObject killedBlock = new JSONObject().put("name", "script").put("status", "fail")
      .put("counts", new JSONObject().put("right", 0).put("wrong", 1).put("ignored", 0).put("exceptions", 0))
      .put("rows", new JSONArray().put(new JSONObject().put("cells", new JSONArray().put(
        new JSONObject().put("row", 2).put("column", 1).put("status", "fail")))));
    JSONObject survivedBlock = new JSONObject().put("name", "script").put("status", "pass")
      .put("counts", new JSONObject().put("right", 1).put("wrong", 0).put("ignored", 0).put("exceptions", 0))
      .put("rows", new JSONArray().put(new JSONObject().put("cells", new JSONArray().put(
        new JSONObject().put("row", 2).put("column", 1).put("status", "pass")))));
    JSONObject document = RunDocument.reduce(List.of(
      new JSONObject().put("event", "table-done").put("path", "Suite.Killed").put("block", killedBlock),
      new JSONObject().put("event", "page-done").put("path", "Suite.Killed").put("type", "mutant")
        .put("counts", RunDocument.countsJson(new TestSummary(0, 1, 0, 0)))
        .put("durationMillis", 1).put("status", "killed"),
      new JSONObject().put("event", "table-done").put("path", "Suite.Survived").put("block", survivedBlock),
      new JSONObject().put("event", "page-done").put("path", "Suite.Survived").put("type", "mutant")
        .put("counts", RunDocument.countsJson(new TestSummary(1, 0, 0, 0)))
        .put("durationMillis", 1).put("status", "survived")
    ), "1", "Suite", "start", 2);

    JSONArray pages = document.getJSONObject("run").getJSONArray("pages");
    assertEquals("killed", pages.getJSONObject(0).getString("status"));
    assertEquals("survived", pages.getJSONObject(1).getString("status"));
    assertEquals(List.of("Suite.Survived"), RunDocument.failedPages(document));
    String xml = JunitXmlWriter.xml(document);
    assertTrue(xml, xml.contains("failures=\"1\""));
    assertTrue(xml, xml.contains("testcase name=\"Suite.Killed\""));
    assertFalse(xml.contains("testcase name=\"Suite.Killed\" classname=\"Suite.Killed\" time=\"0.001\">"));
    assertTrue(xml, xml.contains("Surviving mutant"));
  }
}
