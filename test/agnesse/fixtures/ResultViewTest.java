package agnesse.fixtures;

import agnesse.html.HtmlUtil;
import agnesse.http.MockResponseSender;
import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ResultViewTest {
  @After
  public void clearResponse() {
    AgNesseFixtureContext.sender = null;
  }

  @Test
  public void ndjsonShowsTheTableTheFailureAndTheNote() {
    String html = ResultView.html(
      "{\"event\":\"page-started\",\"path\":\"PropertyAmount\"}\n"
      + "{\"event\":\"table-done\",\"block\":{\"rows\":[{\"cells\":["
      + "{\"value\":\"price\"},"
      + "{\"status\":\"fail\",\"actual\":\"1.00\",\"expected\":\"true\"},"
      + "{\"actual\":\"trial 1 of 1 drew 2.43; shrunk\",\"expected\":\"1\"},"
      + "{\"actual\":\"<script>alert(1)</script>\"},"
      + "{\"symbol\":\"SECRET_token\",\"value\":\"hidden\"},"
      + "{\"symbol\":\"SECRETx\",\"value\":\"shown\"}"
      + "]}]}}\n"
      + "{\"event\":\"output\",\"text\":\"plain note\"}\n"
      + "{\"event\":\"page-done\",\"status\":\"fail\"}\n");

    assertTrue(html, HtmlUtil.isValidTableCellContent(html));
    assertTrue(html, html.contains("<td>price</td>"));
    assertTrue(html, html.contains("<span class=\"fail\">[1.00] expected [true]</span>"));
    assertTrue(html, html.contains("drew 2.43; shrunk"));
    assertTrue(html, html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
    assertTrue(html, html.contains("<span class=\"symbol\" tabindex=\"0\" data-value=\"*****\">$SECRET_token</span>"));
    assertTrue(html, html.contains("<span class=\"symbol\" tabindex=\"0\" data-value=\"shown\">$SECRETx</span>"));
    assertFalse(html, html.contains("&lt;-"));
    assertFalse(html, html.contains("-&gt;["));
    assertTrue(html, html.contains("<p class=\"error\">plain note</p>"));
    assertFalse(html, html.contains("<script>"));
    assertFalse(html, html.contains("class=\"fail\">true"));
    assertFalse(html, html.contains("hidden"));
  }

  @Test
  public void aVariableKeepsItsValueInTheJsonAndShowsItOnHover() {
    String value = "{\"status\":\"rejected\",\"reason\":\"Hobbs in 5815.0 is less than Hobbs out 5815.7\"}";
    String sent = "{\"event\":\"table-done\",\"block\":{\"rows\":[{\"cells\":["
      + "{\"status\":\"symbol\",\"symbol\":\"C1\",\"expected\":\"$C1=\",\"value\":" + org.json.JSONObject.quote(value) + "},"
      + "{\"value\":\"prefix $A->[1] and $B<-[2]\"},"
      + "{\"status\":\"fail\",\"actual\":\"no\",\"expected\":\"prefix $A->[1]\"}"
      + "]}]}}";
    String html = ResultView.html(sent);
    String kept = new org.json.JSONObject(sent).getJSONObject("block").getJSONArray("rows")
      .getJSONObject(0).getJSONArray("cells").getJSONObject(0).getString("value");

    assertEquals(value, kept);
    assertTrue(html, html.contains("data-value=\"{&quot;status&quot;:&quot;rejected&quot;"));
    assertFalse(html, html.contains("title="));
    assertTrue(html, html.contains(">$C1=</span>"));
    assertTrue(html, html.contains(">prefix <span class=\"symbol\" tabindex=\"0\" data-value=\"1\">$A</span> and "
      + "<span class=\"symbol\" tabindex=\"0\" data-value=\"2\">$B</span></td>"));
    assertTrue(html, html.contains("<span class=\"fail\">[no] expected [prefix <span class=\"symbol\" tabindex=\"0\" data-value=\"1\">$A</span>]</span>"));
    String noted = ResultView.html(
      "{\"event\":\"table-done\",\"block\":{\"rows\":["
      + "{\"cells\":[{\"status\":\"fail\",\"actual\":\"no\",\"expected\":\"yes\",\"error\":{\"message\":\"later\"}}]},"
      + "{\"cells\":[],\"scenario\":{\"blocks\":[]}},"
      + "{\"scenario\":{\"blocks\":[]}},"
      + "{\"cells\":[{\"value\":\"a\"},{\"value\":\"b\"}],\"scenario\":{\"blocks\":[]}}"
      + "]}}");
    assertTrue(noted, noted.contains("<td class=\"fail\"><span class=\"fail\">[no] expected [yes]</span> later</td>"));
    assertEquals(3, noted.split("colspan=\"2\"", -1).length - 1);
    assertFalse(noted, noted.contains("colspan=\"1\""));
    assertFalse(html, html.contains("<-["));
    assertFalse(html, html.contains("->["));
  }

  @Test
  public void aRunDocumentAndAnEmptyBodyStillRender() {
    String html = ResultView.html(
      "{\"schemaVersion\":1,\"run\":{\"pages\":[{\"blocks\":[{\"rows\":[{\"cells\":[{\"value\":\"seed\"},{\"actual\":\"1\"}]}]}]}]}}");
    assertTrue(html, html.contains("<td>seed</td>"));
    assertTrue(html, html.contains("<td>1</td>"));
    assertTrue(HtmlUtil.isValidTableCellContent(ResultView.html("")));
    assertTrue(HtmlUtil.isValidTableCellContent(ResultView.html("not json")));
  }

  @Test
  public void aRunWithNoPagesAndAPageWithNoBlocksStayEmpty() {
    assertFalse(ResultView.html("{\"run\":{}}").contains("<td"));
    assertFalse(ResultView.html("{\"run\":{\"pages\":[{\"path\":\"P\"}]}}").contains("<td"));
    String html = ResultView.html("\n{\"event\":\"output\",\"text\":\"kept\"}\n");
    assertTrue(html, html.contains("kept"));
  }

  @Test
  public void aScenarioStaysCollapsedAndKeepsTheBodyBesideTheCall() {
    String html = ResultView.html(
      "{\"event\":\"table-done\",\"block\":{\"rows\":[{\"cells\":[{\"value\":\"pass\"}],"
      + "\"scenario\":{\"status\":\"pass\",\"blocks\":[{\"rows\":[{\"cells\":["
      + "{\"status\":\"fail\",\"actual\":\"no\",\"expected\":\"yes\"}]}]}]}}]}}");
    assertTrue(html, html.contains("<details class=\"scenario-call pass\">"));
    assertTrue(html, html.contains("class=\"when-closed\">▸</span>"));
    assertTrue(html, html.contains("class=\"when-open\">▾</span>"));
    assertTrue(html, html.contains("aria-expanded=\"false\""));
    assertFalse(html, html.contains("<details class=\"scenario-call pass\" open>"));
    assertTrue(html, html.contains("[no] expected [yes]"));
    assertTrue(html, html.contains(">pass</td>"));
  }

  @Test
  public void aScenarioSpansEveryColumnOfItsOwnTable() {
    String html = ResultView.html(
      "{\"event\":\"table-done\",\"block\":{\"name\":\"script\",\"rows\":["
      + "{\"cells\":[{\"value\":\"check\"},{\"value\":\"echo\"},{\"value\":\"a\"},{\"value\":\"b\"}]},"
      + "{\"cells\":[{\"value\":\"greet\"},{\"value\":\"world\"}],\"scenario\":{\"blocks\":["
      + "{\"name\":\"script\",\"rows\":["
      + "{\"cells\":[{\"value\":\"x\"},{\"value\":\"y\"},{\"value\":\"z\"}]},"
      + "{\"cells\":[{\"value\":\"inner\"}],\"scenario\":{\"blocks\":[]}}"
      + "]}]}"
      + "}]}}");

    assertTrue(html, html.contains("<details class=\"scenario-call\">"));
    assertTrue(html, html.contains("colspan=\"4\""));
    assertTrue(html, html.contains("colspan=\"3\""));
    assertFalse(html, html.contains("colspan=\"2\""));
    assertFalse(html, html.contains("colspan=\"1\""));
  }

  @Test
  public void aScenarioWithoutAssertionsHasNoColor() {
    String html = ResultView.html(
      "{\"event\":\"table-done\",\"block\":{\"rows\":[{\"cells\":[{\"value\":\"note\"}],"
      + "\"scenario\":{\"status\":null,\"blocks\":[{\"rows\":[{\"cells\":[{\"value\":\"show\"}]}]}]}}]}}");
    assertTrue(html, html.contains("<details class=\"scenario-call\">"));
    assertFalse(html, html.contains("scenario-call pass"));
    assertFalse(html, html.contains("scenario-call fail"));
    assertFalse(html, html.contains("scenario-call error"));
  }

  @Test
  public void aPassShowsTheResultAndAMatchingFailureStaysPlain() {
    String html = ResultView.html(
      "{\"event\":\"table-done\",\"block\":{\"rows\":[{\"cells\":["
      + "{\"status\":\"pass\",\"actual\":\"2 trials\",\"expected\":\"1\"},"
      + "{\"status\":\"fail\",\"actual\":\"1.00\",\"expected\":\"1.00\"},"
      + "{\"status\":\"fail\",\"expected\":\"true\"},"
      + "{\"status\":\"error\",\"actual\":\"false\",\"expected\":\"true\"}"
      + "]}]}}");
    assertTrue(html, html.contains("<td class=\"pass\">2 trials</td>"));
    assertTrue(html, html.contains("<td class=\"fail\">1.00</td>"));
    assertTrue(html, html.contains("<td class=\"fail\">true</td>"));
    assertTrue(html, html.contains("<span class=\"error\">[false] expected [true]</span>"));
    assertFalse(html, html.contains("expected [1]"));
    assertFalse(html, html.contains("expected [1.00]"));
  }

  @Test
  public void anErrorCellAndAHostileStatusAreSafe() {
    String html = ResultView.html(
      "{\"event\":\"table-done\",\"block\":{\"rows\":[{\"cells\":["
      + "{\"error\":{\"message\":\"<b>boom</b>\"}},"
      + "{\"actual\":\"nope\",\"error\":{\"message\":\"later\"}},"
      + "{\"status\":\"fail\",\"error\":{\"message\":\"kept\"},\"actual\":\"kept-fail\"},"
      + "{\"error\":\"plain\"},"
      + "{\"status\":\"fail><script>\",\"actual\":\"nope\"}"
      + "]}]}}");
    assertTrue(html, html.contains("class=\"error\""));
    assertTrue(html, html.contains("class=\"fail\""));
    assertTrue(html, html.contains("&lt;b&gt;boom&lt;/b&gt;"));
    assertTrue(html, html.contains(">nope later</td>"));
    assertTrue(html, html.contains("class=\"fail\">kept-fail kept</td>"));
    assertFalse(html, html.contains(">plain</td>"));
    assertFalse(html, html.contains("fail><script>"));
    assertTrue(html, html.contains(">nope</td>"));
  }

  @Test
  public void renderedResultReadsTheLastResponse() throws Exception {
    AgNesseFixtureContext.sender = new MockResponseSender();
    AgNesseFixtureContext.sender.send((
      "{\"event\":\"table-done\",\"block\":{\"rows\":[{\"cells\":[{\"actual\":\"1.00\",\"status\":\"fail\"}]}]}}\n"
    ).getBytes());

    String html = new ResultView().renderedResult();

    assertTrue(html, html.contains("class=\"fail\""));
    assertTrue(html, html.contains("1.00"));
    assertTrue(new ResultView().renderedResultContains("1.00"));
    assertFalse(new ResultView().renderedResultContains(null));
  }

  @Test
  public void renderedResultIsEmptyWhenNothingWasRequested() throws Exception {
    String html = new ResultView().renderedResult();
    assertTrue(HtmlUtil.isValidTableCellContent(html));
    assertFalse(html.contains("<td"));
  }
}
