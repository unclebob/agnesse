// Copyright (C) 2003-2009 by Object Mentor, Inc. All rights reserved.
// Released under the terms of the CPL Common Public License version 1.0.
package agnesse.responders;

import java.io.File;

import agnesse.AgNesseContext;
import agnesse.Responder;
import agnesse.http.MockRequest;
import agnesse.http.Request;
import agnesse.http.Response;
import agnesse.responders.editing.EditResponder;
import agnesse.responders.editing.NewPageResponder;
import agnesse.responders.editing.SaveResponder;
import agnesse.responders.files.FileResponder;
import agnesse.responders.refactoring.DeletePageResponder;
import agnesse.responders.refactoring.MovePageResponder;
import agnesse.responders.refactoring.RefactorPageResponder;
import agnesse.responders.refactoring.RenamePageResponder;
import agnesse.responders.run.StopTestResponder;
import agnesse.responders.run.SuiteResponder;
import agnesse.responders.run.TestResponder;
import agnesse.responders.search.SearchPropertiesResponder;
import agnesse.responders.search.SearchResponder;
import org.junit.Before;
import org.junit.Test;
import util.FileUtil;

import static org.junit.Assert.assertEquals;

public class ResponderFactoryTest {
  private ResponderFactory factory;
  private MockRequest request;

  @Before
  public void setUp() throws Exception {
    factory = new ResponderFactory("testDir");
    request = new MockRequest();
  }

  @Test
  public void testGetResponderKey() throws Exception {
    checkResponderKey("railroad", "railroad");
    checkResponderKey("responder=railroad", "railroad");
    checkResponderKey("", "");
  }

  private void checkResponderKey(String queryString, String key) {
    MockRequest request = new MockRequest();
    request.setQueryString(queryString);
    assertEquals(key, factory.getResponderKey(request));
  }

  @Test
  public void testWikiPageResponder() throws Exception {
    request.setResource("SomePage");
    assertResponderType(WikiPageResponder.class);
    request.setResource("");
    assertResponderType(WikiPageResponder.class);
    request.setResource("root");
    assertResponderType(WikiPageResponder.class);
    request.setResource("custom_page");
    assertResponderType(WikiPageResponder.class);
  }

  @Test
  public void testRefactorPageResponder() throws Exception {
    assertResponderTypeMatchesInput("refactor", RefactorPageResponder.class);
  }

  @Test
  public void testDeletePageResponder() throws Exception {
    assertResponderTypeMatchesInput("deletePage", DeletePageResponder.class);
  }

  @Test
  public void testRenamePageResponder() throws Exception {
    assertResponderTypeMatchesInput("renamePage", RenamePageResponder.class);
  }

  @Test
  public void testEditResponder() throws Exception {
    request.addInput("responder", "edit");
    request.setResource("SomePage");
    assertResponderType(EditResponder.class);
  }

  @Test
  public void testSaveResponder() throws Exception {
    assertResponderTypeMatchesInput("saveData", SaveResponder.class);
  }

  @Test
  public void testTestResponder() throws Exception {
    assertResponderTypeMatchesInput("test", TestResponder.class);
  }

  @Test
  public void testSuiteResponder() throws Exception {
    assertResponderTypeMatchesInput("suite", SuiteResponder.class);
  }

  @Test
  public void testMutantsResponder() throws Exception {
    assertResponderTypeMatchesInput("mutants", agnesse.responders.run.MutantsResponder.class);
  }

  @Test
  public void testFileResponder() throws Exception {
    try {
      new File("testDir").mkdir();
      new File("testDir/files").mkdir();
      FileUtil.createFile("testDir/files/someFile", "this is a test");
      request.setResource("files/someFile");
      assertResponderType(FileResponder.class);
    } finally {
      FileUtil.deleteFileSystemDirectory("testDir");
    }
  }

  @Test
  public void testSearchFormResponder() throws Exception {
    assertResponderTypeMatchesInput("searchForm", SearchResponder.class);
  }

  @Test
  public void testSearchResponder() throws Exception {
    assertResponderTypeMatchesInput("search", SearchResponder.class);
  }

  @Test
  public void testNameReponder() throws Exception {
    assertResponderTypeMatchesInput("names", NameWikiPageResponder.class);
  }

  @Test
  public void testCreateExecuteSearchPropertiesResponder() throws Exception {
    assertResponderTypeMatchesInput("executeSearchProperties", SearchPropertiesResponder.class);
  }

  @Test
  public void testCreateMovePageResponer() throws Exception {
    assertResponderTypeMatchesInput("movePage", MovePageResponder.class);
  }

  @Test
  public void testRawContent() throws Exception {
    assertResponderTypeMatchesInput("raw", RawContentResponder.class);
  }

  @Test
  public void testShutdownResponder() throws Exception {
    assertResponderTypeMatchesInput("shutdown", ShutdownResponder.class);
  }

  @Test
  public void testPacketResponder() throws Exception {
    assertResponderTypeMatchesInput("packet", PacketResponder.class);
  }

  @Test
  public void testStopTestResponder() throws Exception {
    assertResponderTypeMatchesInput("stoptest", StopTestResponder.class);
  }

  @Test
  public void testNotFoundResponder() throws Exception {
    request.setResource("$$$");
    assertResponderType(NotFoundResponder.class);
  }

  @Test
  public void testAddingResponders() throws Exception {
    factory.addResponder("custom", WikiPageResponder.class);
    assertResponderTypeMatchesInput("custom", WikiPageResponder.class);
  }

  private void assertResponderType(Class<?> expectedClass) throws Exception {
    Responder responder = factory.makeResponder(request);
    assertEquals(expectedClass, responder.getClass());
  }

  private void assertResponderTypeMatchesInput(String responderType, Class<?> responderClass) throws Exception {
    request.addInput("responder", responderType);
    assertResponderType(responderClass);
  }

  @Test
  public void testNewPageResponder() throws Exception {
    assertResponderTypeMatchesInput("new", NewPageResponder.class);
  }

  @Test
  public void aQueryArgumentIsNotPartOfTheResponderKey() throws Exception {
    request.setResource("SomePage");
    request.setQueryString("search&q=1");
    assertEquals("search", factory.getResponderKey(request));
    assertResponderType(SearchResponder.class);
  }

  @Test
  public void theFilesResourceWithoutASlashUsesTheFileResponder() throws Exception {
    request.setResource("files");
    assertResponderType(FileResponder.class);
  }

  @Test
  public void anUnknownResponderKeyIsRejected() throws Exception {
    request.addInput("responder", "missing");
    try {
      factory.makeResponder(request);
      org.junit.Assert.fail("missing responder");
    } catch (InstantiationException e) {
      assertEquals("No responder for missing", e.getMessage());
    }
  }

  @Test
  public void aResponderThatCannotBeConstructedIsRejected() throws Exception {
    factory.addResponder("broken", BrokenResponder.class);
    request.addInput("responder", "broken");
    try {
      factory.makeResponder(request);
      org.junit.Assert.fail("broken responder");
    } catch (InstantiationException e) {
      assertEquals("Unable to instantiate responder broken", e.getMessage());
    }
  }

  @Test
  public void aResponderCanTakeTheRootPath() throws Exception {
    factory.addResponder("rooted", RootedResponder.class);
    request.addInput("responder", "rooted");
    Responder responder = factory.makeResponder(request);
    assertEquals("testDir", ((RootedResponder) responder).root);
  }

  public static class BrokenResponder implements Responder {
    public BrokenResponder() {
      throw new IllegalStateException("nope");
    }

    @Override
    public Response makeResponse(AgNesseContext context, Request request) {
      return null;
    }
  }

  public static class RootedResponder implements Responder {
    final String root;

    public RootedResponder(String root) {
      this.root = root;
    }

    @Override
    public Response makeResponse(AgNesseContext context, Request request) {
      return null;
    }
  }

}
