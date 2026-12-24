package agnesse.testrunner.run;

import agnesse.testrunner.WikiPageIdentity;
import agnesse.testsystems.TestExecutionException;
import agnesse.testsystems.TestPage;
import agnesse.testsystems.TestSystem;
import agnesse.wiki.WikiPage;

import java.util.List;

public class PerTestSystemTestRun implements TestRun {
  private final PagesByTestSystem pagesByTestSystem;
  private final boolean announceTotal;
  private volatile TestSystem testSystem;
  private RunCoordinator coordinator;

  public PerTestSystemTestRun(List<WikiPage> pages) {
    this(new PagesByTestSystem(pages), true);
  }

  public PerTestSystemTestRun(List<WikiPage> pages, boolean announceTotal) {
    this(new PagesByTestSystem(pages), announceTotal);
  }

  public PerTestSystemTestRun(PagesByTestSystem pagesByTestSystem) {
    this(pagesByTestSystem, true);
  }

  public PerTestSystemTestRun(PagesByTestSystem pagesByTestSystem, boolean announceTotal) {
    this.pagesByTestSystem = pagesByTestSystem;
    this.announceTotal = announceTotal;
  }

  @Override
  public void executeTestPages(RunCoordinator coordinator) throws TestExecutionException {
    this.coordinator = coordinator;
    if (announceTotal) {
      coordinator.announceTotalTestsToRun(pagesByTestSystem.totalTestsToRun());
    }

    for (WikiPageIdentity identity : pagesByTestSystem.identities()) {
      startTestSystemAndExecutePages(identity, pagesByTestSystem.testPagesForIdentity(identity));
    }
  }

  @Override
  public List<WikiPage> getPages() {
    return pagesByTestSystem.testsToRun();
  }

  private void startTestSystemAndExecutePages(WikiPageIdentity identity, List<TestPage> testSystemPages) throws TestExecutionException {
    testSystem = null;
    try {
      if (coordinator.isNotStopped()) {
        testSystem = coordinator.startTestSystem(identity, testSystemPages);
      }

      if (testSystem != null && testSystem.isSuccessfullyStarted()) {
        executeTestSystemPages(testSystemPages, testSystem);
        coordinator.waitForNoTestsInProgress();
      }
    } finally {
      if (coordinator.isNotStopped() && testSystem != null) {
        try {
          testSystem.bye();
        } catch (Exception e) {
          coordinator.reportException(e);
        }
      }
    }
  }

  private void executeTestSystemPages(List<TestPage> pagesInTestSystem, TestSystem testSystem) throws TestExecutionException {
    for (TestPage testPage : pagesInTestSystem) {
      coordinator.announceTestStarted();
      testSystem.runTests(testPage);
    }
  }

  @Override
  public void stop() {
    if (testSystem != null) {
      testSystem.kill();
    }
  }
}
