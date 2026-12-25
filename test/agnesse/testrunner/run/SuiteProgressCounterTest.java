package agnesse.testrunner.run;

import agnesse.AgNesseContext;
import agnesse.testrunner.MultipleTestsRunner;
import agnesse.testrunner.SuiteContentsFinder;
import agnesse.testrunner.SuiteFilter;
import agnesse.testrunner.TestsRunnerListener;
import agnesse.testsystems.Descriptor;
import agnesse.testsystems.TestExecutionException;
import agnesse.testsystems.TestPage;
import agnesse.testsystems.TestSummary;
import agnesse.testsystems.TestSystem;
import agnesse.testsystems.TestSystemFactory;
import agnesse.testsystems.TestSystemListener;
import agnesse.testutil.AgNesseUtil;
import agnesse.wiki.PageData;
import agnesse.wiki.PathParser;
import agnesse.wiki.WikiPage;
import agnesse.wiki.WikiPageProperty;
import agnesse.wiki.WikiPageUtil;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;

public class SuiteProgressCounterTest {
  private AgNesseContext context;
  private WikiPage root;

  @Before
  public void setUp() throws Exception {
    context = AgNesseUtil.makeTestContext();
    root = context.getRootPage();
  }

  @After
  public void tearDown() throws Exception {
    AgNesseUtil.destroyTestContext();
  }

  @Test
  public void aSequentialSuiteAnnouncesTheTestsItRunsWhenAChildIsCrossReferenced() throws Exception {
    WikiPage suite = suite("SuiteSeqChild");
    addTest(suite, "TestA", "child\n");
    link(suite, "[TestA](>TestA)\n");

    assertRunMatchesAnnouncement(suite, false, Map.of("SuiteSeqChild.TestA", 1));
  }

  @Test
  public void aParallelSuiteAnnouncesTheTestsItRunsWhenAChildIsCrossReferenced() throws Exception {
    WikiPage suite = suite("SuiteParChild");
    parallel(suite);
    addTest(suite, "TestA", "child\n");
    addTest(suite, "TestB", "child\n");
    link(suite, "[TestA](>TestA)\n[TestB](>TestB)\n");

    assertRunMatchesAnnouncement(suite, false, Map.of(
      "SuiteParChild.TestA", 1,
      "SuiteParChild.TestB", 1));
  }

  @Test
  public void aSequentialSuiteRunsASharedCrossReferenceOnce() throws Exception {
    WikiPage suite = suite("SuiteSeqShared");
    addTest(suite, "TestA", "[Shared](.Shared)\n");
    addTest(suite, "TestB", "[Shared](.Shared)\n");
    addTest(root, "Shared", "shared\n");

    assertRunMatchesAnnouncement(suite, false, Map.of(
      "SuiteSeqShared.TestA", 1,
      "SuiteSeqShared.TestB", 1,
      "Shared", 1));
  }

  @Test
  public void aParallelSuiteRunsASharedCrossReferenceOnce() throws Exception {
    WikiPage suite = suite("SuiteParShared");
    parallel(suite);
    addTest(suite, "TestA", "[Shared](.Shared)\n");
    addTest(suite, "TestB", "[Shared](.Shared)\n");
    addTest(root, "Shared", "shared\n");

    assertRunMatchesAnnouncement(suite, false, Map.of(
      "SuiteParShared.TestA", 1,
      "SuiteParShared.TestB", 1,
      "Shared", 1));
  }

  @Test
  public void aSequentialMutantsRunAnnouncesThePagesItRunsWhenAMutantIsCrossReferenced() throws Exception {
    WikiPage suite = suite("SuiteSeqMut");
    addTest(suite, "TestA", "child\n");
    addMutant(suite, "KilledCase", "mutant\n");
    link(suite, "[TestA](>TestA)\n[KilledCase](>KilledCase)\n");

    assertRunMatchesAnnouncement(suite, true, Map.of(
      "SuiteSeqMut.TestA", 1,
      "SuiteSeqMut.KilledCase", 1));
  }

  @Test
  public void aParallelMutantsRunAnnouncesThePagesItRunsWhenAMutantIsCrossReferenced() throws Exception {
    WikiPage suite = suite("SuiteParMut");
    parallel(suite);
    addTest(suite, "TestA", "child\n");
    addMutant(suite, "KilledCase", "mutant\n");
    link(suite, "[TestA](>TestA)\n[KilledCase](>KilledCase)\n");

    assertRunMatchesAnnouncement(suite, true, Map.of(
      "SuiteParMut.TestA", 1,
      "SuiteParMut.KilledCase", 1));
  }

  @Test
  public void aSuiteWithoutCrossReferencesAnnouncesTheTestsItRuns() throws Exception {
    WikiPage suite = suite("SuitePlain");
    addTest(suite, "TestA", "child\n");
    addTest(suite, "TestB", "child\n");

    assertRunMatchesAnnouncement(suite, false, Map.of(
      "SuitePlain.TestA", 1,
      "SuitePlain.TestB", 1));
  }

  @Test
  public void aSequentialSuiteCountsSuiteSetUpAndTearDownInTheAnnouncedTotal() throws Exception {
    WikiPage suite = suite("SuiteSeqSetup");
    addAdjunct(suite, "SuiteSetUp");
    addTest(suite, "TestA", "child\n");
    addAdjunct(suite, "SuiteTearDown");
    link(suite, "[TestA](>TestA)\n");

    assertRunMatchesAnnouncement(suite, false, Map.of(
      "SuiteSeqSetup.SuiteSetUp", 1,
      "SuiteSeqSetup.TestA", 1,
      "SuiteSeqSetup.SuiteTearDown", 1));
  }

  private void assertRunMatchesAnnouncement(WikiPage suite, boolean mutants, Map<String, Integer> expected)
    throws TestExecutionException {
    RecordingRun recording = new RecordingRun();
    List<WikiPage> pages = finder(suite, mutants);
    MultipleTestsRunner runner = new MultipleTestsRunner(new SuiteTestRun(suite, pages), recording);
    runner.addTestSystemListener(recording);
    runner.executeTestPages();

    assertEquals(expected, recording.counts());
    assertEquals(recording.executed(), recording.announced.get());
  }

  private List<WikiPage> finder(WikiPage suite, boolean mutants) {
    SuiteFilter filter = mutants ? SuiteFilter.MATCH_ALL.includingMutants() : SuiteFilter.MATCH_ALL;
    return new SuiteContentsFinder(suite, filter, root).getAllPagesToRunForThisSuite();
  }

  private WikiPage suite(String name) {
    WikiPage page = WikiPageUtil.addPage(root, PathParser.parse(name), "suite\n");
    PageData data = page.getData();
    data.setAttribute("Suite");
    page.commit(data);
    return page;
  }

  private void parallel(WikiPage suite) {
    PageData data = suite.getData();
    data.setAttribute(WikiPageProperty.PARALLEL, "2");
    suite.commit(data);
  }

  private void link(WikiPage page, String extra) {
    PageData data = page.getData();
    data.setContent(data.getContent() + extra);
    page.commit(data);
  }

  private WikiPage addTest(WikiPage parent, String name, String content) {
    return addPage(parent, name, content, "Test");
  }

  private WikiPage addMutant(WikiPage parent, String name, String content) {
    return addPage(parent, name, content, "Mutant");
  }

  private WikiPage addAdjunct(WikiPage parent, String name) {
    return addPage(parent, name, name + "\n", "test-adjunct");
  }

  private WikiPage addPage(WikiPage parent, String name, String content, String type) {
    WikiPage page = WikiPageUtil.addPage(parent, PathParser.parse(name), content);
    PageData data = page.getData();
    data.setAttribute(type);
    page.commit(data);
    return page;
  }

  private static final class RecordingRun implements TestSystemFactory, TestsRunnerListener, TestSystemListener {
    private final AtomicInteger announced = new AtomicInteger(-1);
    private final List<String> names = new CopyOnWriteArrayList<>();

    @Override
    public void announceNumberTestsToRun(int testsToRun) {
      announced.set(testsToRun);
    }

    @Override
    public void unableToStartTestSystem(String testSystemName, Throwable cause) {
    }

    @Override
    public TestSystem create(Descriptor descriptor) {
      return new RecordingSystem();
    }

    private Map<String, Integer> counts() {
      Map<String, Integer> counts = new LinkedHashMap<>();
      for (String name : names) {
        counts.put(name, counts.getOrDefault(name, 0) + 1);
      }
      return counts;
    }

    private int executed() {
      return names.size();
    }

    private final class RecordingSystem implements TestSystem {
      private final List<TestSystemListener> listeners = new ArrayList<>();
      private volatile boolean started;

      @Override public String getName() { return "slim"; }
      @Override public void start() { started = true; }
      @Override public void bye() { started = false; }
      @Override public void kill() { started = false; }
      @Override public boolean isSuccessfullyStarted() { return started; }
      @Override public void addTestSystemListener(TestSystemListener listener) { listeners.add(listener); }

      @Override
      public void runTests(TestPage pageToTest) {
        names.add(pageToTest.getFullPath());
        for (TestSystemListener listener : listeners) {
          listener.testComplete(pageToTest, new TestSummary(1, 0, 0, 0));
        }
      }
    }
  }
}
