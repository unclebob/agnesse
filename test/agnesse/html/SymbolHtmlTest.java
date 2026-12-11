package agnesse.html;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class SymbolHtmlTest {
  private static final String HOBBS = "{\"status\":\"rejected\",\"reason\":\"Hobbs in 5815.0 is less than Hobbs out 5815.7\"}";

  @Test
  public void anAssignmentShowsTheWikiSpellingAndTheValueOnHover() {
    String html = SymbolHtml.assigned("C1", HOBBS, "$C1=");

    assertEquals("<span class=\"symbol\" tabindex=\"0\" data-value=\"" + quoted(HOBBS) + "\">$C1=</span>", html);
    assertFalse(html.contains("title="));
    assertFalse(html.contains("<-["));
  }

  @Test
  public void aBareSymbolAndASpacedAssignmentKeepTheWrittenForm() {
    assertEquals(span("$C1", "7"), SymbolHtml.assigned("C1", "7", "$C1"));
    assertEquals(span("$C1 =", "7"), SymbolHtml.assigned("C1", "7", "  $C1 =  "));
    assertEquals(span("$C1", "7"), SymbolHtml.assigned("C1", "7", "not the symbol"));
    assertEquals(span("$C1", ""), SymbolHtml.assigned("C1", null, null));
  }

  @Test
  public void aSecretAssignmentHidesTheValue() {
    String html = SymbolHtml.assigned("SECRET_token", "hidden", "$SECRET_token=");

    assertEquals(span("$SECRET_token=", "*****"), html);
    assertFalse(html.contains("hidden"));
    assertEquals(span("$SECRETx", "shown"), SymbolHtml.assigned("SECRETx", "shown", "$SECRETx"));
  }

  @Test
  public void substitutionsAndAssignmentsInOneCellHoverSeparately() {
    String html = SymbolHtml.text("prefix $A->[1] and $B<-[2]");

    assertEquals("prefix " + span("$A", "1") + " and " + span("$B", "2"), html);
    assertFalse(html.contains("->["));
    assertFalse(html.contains("<-["));
  }

  @Test
  public void aValueKeepsBracketsQuotesAnglesAndNewlines() {
    assertEquals("seen " + span("$list", "[a, b]") + "!", SymbolHtml.text("seen $list->[[a, b]]!"));
    assertEquals(span("$Q", "\"hi\""), SymbolHtml.text("$Q->[\"hi\"]"));
    assertEquals(span("$S", "<b>"), SymbolHtml.text("$S->[<b>]"));
    assertEquals(span("$N", "a&b"), SymbolHtml.text("$N->[a&b]"));
    assertEquals(span("$N", "a\nb"), SymbolHtml.text("$N->[a\nb]"));
    assertEquals(span("$N", "a\r\nb"), SymbolHtml.text("$N->[a\r\nb]"));
  }

  @Test
  public void aBacktickNameAndAUnicodeNameStayIntact() {
    assertEquals(span("$`hobbs out`", "5"), SymbolHtml.text("$`hobbs out`->[5]"));
    assertEquals(span("$\u00e9", "noir"), SymbolHtml.text("$\u00e9->[noir]"));
    assertEquals(span("$A0", "0"), SymbolHtml.text("$A0->[0]"));
    assertEquals(span("$A1", "9"), SymbolHtml.text("$A1->[9]"));
    assertEquals(span("$A9", "9"), SymbolHtml.text("$A9->[9]"));
    assertEquals(span("$A_b", "1"), SymbolHtml.text("$A_b->[1]"));
    assertEquals(span("$`SECRET_token`", "*****"), SymbolHtml.text("$`SECRET_token`->[hidden]"));
    assertEquals("$\u0060no", SymbolHtml.text("$\u0060no"));
    assertEquals("$5-&gt;[9]", SymbolHtml.text("$5->[9]"));
    assertEquals("cost $5 then " + span("$A", "1"), SymbolHtml.text("cost $5 then $A->[1]"));
    assertEquals(span("$count", "1"), SymbolHtml.assigned("count", "1", "$count=="));
  }

  @Test
  public void anUnclosedOrOrdinaryDollarIsLeftAsText() {
    assertEquals("$A-&gt;[no end", SymbolHtml.text("$A->[no end"));
    assertEquals("$list-&gt;[[a]", SymbolHtml.text("$list->[[a]"));
    assertEquals("cost is $5", SymbolHtml.text("cost is $5"));
    assertEquals("see $Name please", SymbolHtml.text("see $Name please"));
    assertEquals("ends $", SymbolHtml.text("ends $"));
    assertEquals("$``-&gt;[x]", SymbolHtml.text("$\u0060\u0060->[x]"));
    assertEquals("plain", SymbolHtml.text("plain"));
    assertEquals("", SymbolHtml.text(null));
    assertEquals("", SymbolHtml.text(""));
    assertEquals("1 &lt; 0", SymbolHtml.text("1 < 0"));
  }

  @Test
  public void aSecretSubstitutionIsMaskedAndAFollowingSymbolIsKept() {
    String html = SymbolHtml.text("$SECRET_token->[hidden] $count->[4]");

    assertEquals(span("$SECRET_token", "*****") + " " + span("$count", "4"), html);
    assertFalse(html.contains("hidden"));
  }

  private static String span(String visible, String value) {
    return "<span class=\"symbol\" tabindex=\"0\" data-value=\"" + attr(value) + "\">" + visible + "</span>";
  }

  private static String quoted(String value) {
    return attr(value);
  }

  private static String attr(String value) {
    return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
      .replace("\"", "&quot;").replace("\r", "&#13;").replace("\n", "&#10;");
  }
}
