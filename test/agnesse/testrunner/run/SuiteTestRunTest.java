package agnesse.testrunner.run;

import agnesse.AgNesseContext;
import agnesse.testrunner.MultipleTestsRunner;
import agnesse.testrunner.SuiteContentsFinder;
import agnesse.testsystems.Descriptor;
import agnesse.testsystems.TestExecutionException;
import agnesse.testsystems.TestPage;
import agnesse.testsystems.TestSummary;
import agnesse.testsystems.TestSystem;
import agnesse.testsystems.TestSystemFactory;
import agnesse.testsystems.TestSystemListener;
import agnesse.testsystems.UnableToStartException;
import agnesse.testsystems.UnableToStopException;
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
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SuiteTestRunTest {
  private AgNesseContext context;
  private WikiPage root;
  private RecordingSystems systems;

  @Before
  public void setUp() throws Exception {
    context = AgNesseUtil.makeTestContext();
    root = context.getRootPage();
    systems = new RecordingSystems(80);
  }

  @After
  public void tearDown() throws Exception {
    AgNesseUtil.destroyTestContext();
  }

  @Test
  public void getPagesReturnsThePagesTheRunWasGiven() {
    WikiPage suite = suite("SuitePages");
    WikiPage test = addTest(suite, "TestA");

    SuiteTestRun run = new SuiteTestRun(suite, pages(suite));

    assertEquals(List.of(test.getName()), run.getPages().stream().map(WikiPage::getName).toList());
  }

  @Test
  public void anEmptyParallelSuiteStartsNoSlimProcess() throws Exception {
    WikiPage suite = suite("SuiteEmpty");
    parallel(suite, "true");

    run(suite);

    assertEquals(0, systems.finishedTests().size());
    assertEquals(0, systems.maxLive.get());
  }

  @Test
  public void aSuiteWithoutParallelRunsOneSlimProcessAtATime() throws Exception {
    WikiPage suite = suite("SuiteSeq");
    addTest(suite, "TestA");
    addTest(suite, "TestB");
    addTest(suite, "TestC");

    run(suite);

    assertEquals(1, systems.maxLive.get());
    assertEquals(List.of("SuiteSeq.TestA", "SuiteSeq.TestB", "SuiteSeq.TestC"), systems.finishedTests());
  }

  @Test
  public void aParallelSuiteHonorsAnExplicitCoreLimit() throws Exception {
    WikiPage suite = suite("SuitePar");
    parallel(suite, "2");
    addTest(suite, "TestA");
    addTest(suite, "TestB");
    addTest(suite, "TestC");
    addTest(suite, "TestD");

    run(suite);

    assertEquals(4, systems.finishedTests().size());
    assertTrue("expected overlapping Slim processes, max=" + systems.maxLive.get(), systems.maxLive.get() >= 2);
    assertTrue("core limit 2 exceeded, max=" + systems.maxLive.get(), systems.maxLive.get() <= 2);
  }

  @Test
  public void aParallelSuiteWithoutACoreLimitUsesAvailableProcessors() throws Exception {
    WikiPage suite = suite("SuiteAll");
    parallel(suite, "true");
    int cores = Runtime.getRuntime().availableProcessors();
    for (int i = 0; i < Math.max(2, cores); i++) {
      addTest(suite, "Test" + i);
    }

    run(suite);

    assertEquals(Math.max(2, cores), systems.finishedTests().size());
    assertTrue(systems.maxLive.get() <= cores);
    if (cores > 1) {
      assertTrue(systems.maxLive.get() >= 2);
    }
  }

  @Test
  public void aSequentialSubsuiteWaitsForParallelWorkThenRunsAlone() throws Exception {
    WikiPage suite = suite("SuiteMix");
    parallel(suite, "2");
    addTest(suite, "A_Test");
    addTest(suite, "B_Test");
    WikiPage sequential = suite(suite, "M_Suite");
    parallel(sequential, "false");
    addTest(sequential, "C_Test");
    addTest(sequential, "D_Test");
    addTest(suite, "Z_Test");

    run(suite);

    assertEquals(5, systems.finishedTests().size());
    assertTrue(systems.maxLive.get() <= 2);
    systems.assertExclusive("SuiteMix.M_Suite.C_Test", "SuiteMix.M_Suite.D_Test");
    systems.assertFinishedBefore("SuiteMix.A_Test", "SuiteMix.M_Suite.C_Test");
    systems.assertFinishedBefore("SuiteMix.B_Test", "SuiteMix.M_Suite.C_Test");
    systems.assertFinishedBefore("SuiteMix.M_Suite.D_Test", "SuiteMix.Z_Test");
    systems.assertLiveWhenStarted("SuiteMix.M_Suite.C_Test", 1);
  }

  @Test
  public void anUnsetSubsuiteOfAParallelSuiteRunsInParallel() throws Exception {
    WikiPage suite = suite("SuiteInherit");
    parallel(suite, "2");
    WikiPage nested = suite(suite, "M_Suite");
    addTest(nested, "C_Test");
    addTest(nested, "D_Test");
    addTest(nested, "E_Test");

    run(suite);

    assertEquals(3, systems.finishedTests().size());
    assertTrue("expected overlapping Slim processes, max=" + systems.maxLive.get(), systems.maxLive.get() >= 2);
    assertTrue("core limit 2 exceeded, max=" + systems.maxLive.get(), systems.maxLive.get() <= 2);
  }

  @Test
  public void anUnsetSubsuiteOfASequentialSuiteStaysSequential() throws Exception {
    WikiPage suite = suite("SuiteSeqOuter");
    WikiPage nested = suite(suite, "SuiteInner");
    addTest(nested, "TestA");
    addTest(nested, "TestB");
    addTest(nested, "TestC");

    run(suite);

    assertEquals(1, systems.maxLive.get());
    assertEquals(3, systems.finishedTests().size());
  }

  @Test
  public void unsetInheritanceCascadesThroughNestedSubsuites() throws Exception {
    WikiPage suite = suite("SuiteCascade");
    parallel(suite, "2");
    WikiPage middle = suite(suite, "SuiteMiddle");
    WikiPage inner = suite(middle, "SuiteInner");
    addTest(inner, "TestA");
    addTest(inner, "TestB");
    addTest(inner, "TestC");

    run(suite);

    assertEquals(3, systems.finishedTests().size());
    assertTrue("expected overlapping Slim processes, max=" + systems.maxLive.get(), systems.maxLive.get() >= 2);
    assertTrue("core limit 2 exceeded, max=" + systems.maxLive.get(), systems.maxLive.get() <= 2);
  }

  @Test
  public void descendantsOfAnExplicitSequentialSubsuiteStaySequential() throws Exception {
    WikiPage suite = suite("SuiteBarrier");
    parallel(suite, "2");
    WikiPage sequential = suite(suite, "M_Suite");
    parallel(sequential, "false");
    WikiPage nested = suite(sequential, "SuiteInner");
    parallel(nested, "4");
    addTest(nested, "C_Test");
    addTest(nested, "D_Test");
    WikiPage unset = suite(sequential, "N_Suite");
    addTest(unset, "E_Test");
    addTest(unset, "F_Test");

    run(suite);

    assertEquals(4, systems.finishedTests().size());
    assertEquals(1, systems.maxLive.get());
    systems.assertExclusive("SuiteBarrier.M_Suite.SuiteInner.C_Test", "SuiteBarrier.M_Suite.SuiteInner.D_Test",
      "SuiteBarrier.M_Suite.N_Suite.E_Test", "SuiteBarrier.M_Suite.N_Suite.F_Test");
  }

  @Test
  public void aParallelSubsuiteUnderASequentialSuiteStaysSequential() throws Exception {
    WikiPage suite = suite("SuiteOuter");
    WikiPage nested = suite(suite, "SuiteInner");
    parallel(nested, "4");
    addTest(nested, "TestA");
    addTest(nested, "TestB");
    addTest(nested, "TestC");

    run(suite);

    assertEquals(1, systems.maxLive.get());
    assertEquals(3, systems.finishedTests().size());
  }

  @Test
  public void aNestedParallelSuiteRespectsTheLowerCoreLimit() throws Exception {
    WikiPage suite = suite("SuiteOuter");
    parallel(suite, "4");
    WikiPage nested = suite(suite, "SuiteInner");
    parallel(nested, "1");
    addTest(nested, "TestA");
    addTest(nested, "TestB");
    addTest(nested, "TestC");

    run(suite);

    assertEquals(3, systems.finishedTests().size());
    assertEquals(1, systems.maxLive.get());
  }

  @Test
  public void aParallelSuiteReusesSlimProcessesUpToTheCoreLimit() throws Exception {
    WikiPage suite = suite("SuiteReuse");
    parallel(suite, "2");
    for (int i = 0; i < 8; i++) {
      addTest(suite, "Test" + i);
    }

    run(suite);

    assertEquals(8, systems.finishedTests().size());
    assertTrue("spawned " + systems.created.get() + " Slim processes", systems.created.get() <= 2);
    assertEquals(0, systems.live.get());
  }

  @Test
  public void aParallelWorkerRestartsSlimAfterACrashAndKeepsGoing() throws Exception {
    systems = new RecordingSystems(20);
    systems.crashOn("SuiteCrash.A_CrashTest");
    WikiPage suite = suite("SuiteCrash");
    parallel(suite, "1");
    addTest(suite, "A_CrashTest");
    addTest(suite, "B_AfterTest");

    run(suite);

    assertEquals(List.of("SuiteCrash.B_AfterTest"), systems.finishedTests());
    assertTrue(systems.created.get() >= 2);
    assertEquals(0, systems.live.get());
  }

  @Test
  public void stoppingASequentialRunIsSafe() throws Exception {
    WikiPage suite = suite("SuiteSeqStop");
    addTest(suite, "TestA");
    SuiteTestRun run = new SuiteTestRun(suite, pages(suite));
    run.stop();
    assertEquals(List.of("TestA"), run.getPages().stream().map(WikiPage::getName).toList());
  }

  @Test
  public void stoppingAParallelRunKillsEveryLiveSlimProcess() throws Exception {
    systems = new RecordingSystems(400);
    WikiPage suite = suite("SuiteStop");
    parallel(suite, "2");
    addTest(suite, "TestA");
    addTest(suite, "TestB");

    SuiteTestRun run = new SuiteTestRun(suite, pages(suite));
    MultipleTestsRunner runner = new MultipleTestsRunner(run, systems);
    Thread stopper = new Thread(() -> {
      try {
        Thread.sleep(80);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      runner.stop();
    });
    stopper.start();
    runner.executeTestPages();
    stopper.join();

    assertEquals(0, systems.live.get());
    assertTrue(systems.killed.get() >= 1);
  }

  private void run(WikiPage suite) throws TestExecutionException {
    MultipleTestsRunner runner = new MultipleTestsRunner(new SuiteTestRun(suite, pages(suite)), systems);
    runner.executeTestPages();
  }

  private List<WikiPage> pages(WikiPage suite) {
    return new SuiteContentsFinder(suite, null, root).getAllPagesToRunForThisSuite();
  }

  private WikiPage suite(String name) {
    return suite(root, name);
  }

  private WikiPage suite(WikiPage parent, String name) {
    WikiPage page = WikiPageUtil.addPage(parent, PathParser.parse(name), "suite\n");
    PageData data = page.getData();
    data.setAttribute("Suite");
    page.commit(data);
    return page;
  }

  private void parallel(WikiPage suite, String value) {
    PageData data = suite.getData();
    data.setAttribute(WikiPageProperty.PARALLEL, value);
    suite.commit(data);
  }

  private WikiPage addTest(WikiPage suite, String name) {
    WikiPage page = WikiPageUtil.addPage(suite, PathParser.parse(name), "test\n");
    PageData data = page.getData();
    data.setAttribute("Test");
    page.commit(data);
    return page;
  }

  private static final class RecordingSystems implements TestSystemFactory {
    private final int pauseMillis;
    private final AtomicInteger live = new AtomicInteger();
    private final AtomicInteger maxLive = new AtomicInteger();
    private final AtomicInteger killed = new AtomicInteger();
    private final AtomicInteger created = new AtomicInteger();
    private final List<Span> spans = new CopyOnWriteArrayList<>();
    private final List<LiveAtStart> liveAtStart = new CopyOnWriteArrayList<>();
    private volatile String crashOn;

    private RecordingSystems(int pauseMillis) {
      this.pauseMillis = pauseMillis;
    }

    @Override
    public TestSystem create(Descriptor descriptor) {
      created.incrementAndGet();
      return new RecordingSystem();
    }

    private void crashOn(String page) {
      crashOn = page;
    }

    private List<String> finishedTests() {
      List<String> names = new ArrayList<>();
      for (Span span : spans) {
        if (span.name.contains("Test") || span.name.contains("_Test")) {
          names.add(span.name);
        }
      }
      return names;
    }

    private void assertExclusive(String... names) {
      for (Span span : spans) {
        if (!contains(names, span.name)) {
          continue;
        }
        for (Span other : spans) {
          if (span == other || contains(names, other.name)) {
            continue;
          }
          assertTrue(span.name + " overlapped " + other.name, span.end <= other.start || other.end <= span.start);
        }
      }
    }

    private void assertLiveWhenStarted(String name, int expected) {
      for (LiveAtStart sample : liveAtStart) {
        if (sample.name.equals(name)) {
          assertEquals(name + " started with live Slim processes", expected, sample.live);
          return;
        }
      }
      throw new AssertionError("missing start of " + name);
    }

    private void assertFinishedBefore(String first, String second) {
      Span a = span(first);
      Span b = span(second);
      assertTrue(first + " should finish before " + second + " starts", a.end <= b.start);
    }

    private Span span(String name) {
      for (Span span : spans) {
        if (span.name.equals(name)) {
          return span;
        }
      }
      throw new AssertionError("missing " + name);
    }

    private static boolean contains(String[] names, String name) {
      for (String candidate : names) {
        if (candidate.equals(name)) {
          return true;
        }
      }
      return false;
    }

    private final class RecordingSystem implements TestSystem {
      private final List<TestSystemListener> listeners = new ArrayList<>();
      private volatile boolean started;
      private volatile boolean stopped;

      @Override
      public String getName() {
        return "slim";
      }

      @Override
      public void start() throws UnableToStartException {
        started = true;
        int now = live.incrementAndGet();
        maxLive.accumulateAndGet(now, Math::max);
      }

      @Override
      public void bye() throws UnableToStopException {
        stop(false);
      }

      @Override
      public void kill() {
        killed.incrementAndGet();
        stop(true);
      }

      private void stop(boolean killedNow) {
        if (!stopped && started) {
          stopped = true;
          live.decrementAndGet();
        }
      }

      @Override
      public void runTests(TestPage pageToTest) throws TestExecutionException {
        long start = System.nanoTime();
        liveAtStart.add(new LiveAtStart(pageToTest.getFullPath(), live.get()));
        for (TestSystemListener listener : listeners) {
          listener.testStarted(pageToTest);
        }
        try {
          Thread.sleep(pauseMillis);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          throw new TestExecutionException(e);
        }
        if (stopped) {
          throw new TestExecutionException("killed");
        }
        if (pageToTest.getFullPath().equals(crashOn)) {
          stop(true);
          TestExecutionException crash = new TestExecutionException("slim crashed");
          for (TestSystemListener listener : listeners) {
            listener.testSystemStopped(this, crash);
          }
          throw crash;
        }
        for (TestSystemListener listener : listeners) {
          listener.testComplete(pageToTest, new TestSummary(1, 0, 0, 0));
        }
        spans.add(new Span(pageToTest.getFullPath(), start, System.nanoTime()));
      }

      @Override
      public boolean isSuccessfullyStarted() {
        return started && !stopped;
      }

      @Override
      public void addTestSystemListener(TestSystemListener listener) {
        listeners.add(listener);
      }
    }

    private record Span(String name, long start, long end) {
    }

    private record LiveAtStart(String name, int live) {
    }
  }
}
