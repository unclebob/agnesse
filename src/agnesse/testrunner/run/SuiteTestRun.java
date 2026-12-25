package agnesse.testrunner.run;

import agnesse.testsystems.TestExecutionException;
import agnesse.testsystems.TestPage;
import agnesse.testsystems.TestSystem;
import agnesse.testrunner.WikiPageIdentity;
import agnesse.wiki.PathParser;
import agnesse.wiki.WikiPage;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Runs a suite. Sequential suites keep one Slim process at a time. Parallel
 * suites start concurrent Slim processes up to the suite core limit. A
 * subsuite with no parallel setting inherits its parent's effective mode.
 */
public class SuiteTestRun implements TestRun {
  private final WikiPage suite;
  private final List<WikiPage> pages;
  private final SuitePlan.Node plan;
  private final List<TestRun> active = new CopyOnWriteArrayList<>();
  private volatile boolean stopped;
  private volatile ExecutorService pool;
  private volatile WorkerSlimPool workers;

  public SuiteTestRun(WikiPage suite, List<WikiPage> pages) {
    this.suite = suite;
    this.pages = uniquePages(pages);
    this.plan = SuitePlan.build(suite, this.pages);
  }

  private static List<WikiPage> uniquePages(List<WikiPage> pages) {
    List<WikiPage> unique = new ArrayList<>();
    Set<String> seen = new LinkedHashSet<>();
    for (WikiPage page : pages) {
      if (seen.add(PathParser.render(page.getFullPath()))) {
        unique.add(page);
      }
    }
    return List.copyOf(unique);
  }

  @Override
  public void executeTestPages(RunCoordinator coordinator) throws TestExecutionException {
    SuiteParallelism mode = SuiteParallelism.from(suite);
    if (!mode.parallel()) {
      runSequential(pages, coordinator, true);
      return;
    }
    coordinator.announceTotalTestsToRun(new PagesByTestSystem(pages).totalTestsToRun());
    pool = Executors.newFixedThreadPool(mode.coreLimit());
    workers = new WorkerSlimPool(mode.coreLimit());
    try {
      execute(plan, mode, workers.coordinator(coordinator), new Semaphore(mode.coreLimit()));
    } finally {
      shutdownWorkers();
      shutdownPool();
    }
  }

  @Override
  public List<WikiPage> getPages() {
    return pages;
  }

  @Override
  public void stop() {
    stopped = true;
    for (TestRun run : active) {
      run.stop();
    }
    ExecutorService current = pool;
    if (current != null) {
      current.shutdownNow();
    }
    WorkerSlimPool currentWorkers = workers;
    if (currentWorkers != null) {
      currentWorkers.kill();
    }
  }

  private void execute(SuitePlan.Node node, SuiteParallelism inherited, RunCoordinator coordinator, Semaphore inheritedSlots)
    throws TestExecutionException {
    if (node instanceof SuitePlan.TestNode test) {
      runSequential(List.of(test.page()), coordinator, false);
      return;
    }
    SuitePlan.SuiteNode suiteNode = (SuitePlan.SuiteNode) node;
    SuiteParallelism mode = effectiveMode(suiteNode, inherited);
    if (!mode.parallel()) {
      drainWorkers();
      runExclusive(suiteNode, coordinator);
      return;
    }
    trimWorkers(mode.coreLimit());
    runParallel(suiteNode, mode, coordinator, inheritedSlots);
  }

  private SuiteParallelism effectiveMode(SuitePlan.SuiteNode suiteNode, SuiteParallelism inherited) {
    return suiteNode.page() == suite ? suiteNode.mode() : suiteNode.mode().under(inherited);
  }

  private void runExclusive(SuitePlan.SuiteNode suiteNode, RunCoordinator coordinator) throws TestExecutionException {
    enterSequential();
    try {
      runSequential(suiteNode.pages(), coordinator, false);
    } finally {
      leaveSequential();
    }
  }

  private void runParallel(SuitePlan.SuiteNode suiteNode, SuiteParallelism mode, RunCoordinator coordinator,
                           Semaphore inheritedSlots) throws TestExecutionException {
    Semaphore slots = new Semaphore(mode.coreLimit());
    List<Future<?>> running = new ArrayList<>();
    try {
      for (SuitePlan.Node child : suiteNode.children()) {
        if (stopped || !coordinator.isNotStopped()) {
          break;
        }
        schedule(child, mode, coordinator, slots, inheritedSlots, running);
      }
      waitFor(running);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new TestExecutionException(e);
    }
  }

  private void schedule(SuitePlan.Node child, SuiteParallelism mode, RunCoordinator coordinator, Semaphore slots,
                        Semaphore inheritedSlots, List<Future<?>> running) throws InterruptedException, TestExecutionException {
    if (isExclusive(child, mode) || child instanceof SuitePlan.SuiteNode) {
      waitFor(running);
      execute(child, mode, coordinator, slots);
      trimWorkers(mode.coreLimit());
      return;
    }
    running.add(submit(child, coordinator, slots, inheritedSlots));
  }

  private boolean isExclusive(SuitePlan.Node child, SuiteParallelism parent) {
    if (!(child instanceof SuitePlan.SuiteNode suiteNode)) {
      return false;
    }
    return !suiteNode.mode().under(parent).parallel();
  }

  private Future<?> submit(SuitePlan.Node child, RunCoordinator coordinator, Semaphore local, Semaphore inherited) {
    return pool.submit(() -> {
      try {
        local.acquire();
        if (inherited != local) {
          inherited.acquire();
        }
        enterParallel();
        borrowWorker();
        try {
          execute(child, SuiteParallelism.unbounded(), noWait(coordinator), local);
        } finally {
          releaseWorker();
          leaveParallel();
          if (inherited != local) {
            inherited.release();
          }
          local.release();
        }
      } catch (Exception e) {
        coordinator.reportException(e);
      }
    });
  }

  private void runSequential(List<WikiPage> toRun, RunCoordinator coordinator, boolean announce) throws TestExecutionException {
    if (toRun.isEmpty() || stopped || !coordinator.isNotStopped()) {
      return;
    }
    PerTestSystemTestRun run = new PerTestSystemTestRun(toRun, announce);
    active.add(run);
    try {
      run.executeTestPages(coordinator);
    } finally {
      active.remove(run);
    }
  }

  private void waitFor(List<Future<?>> running) throws InterruptedException, TestExecutionException {
    TestExecutionException failure = null;
    for (Future<?> future : running) {
      try {
        future.get();
      } catch (Exception e) {
        if (failure == null) {
          failure = new TestExecutionException(e);
        }
      }
    }
    running.clear();
    if (failure != null) {
      throw failure;
    }
  }

  private final Object gate = new Object();
  private int parallelLive;
  private boolean sequentialLive;

  private void enterParallel() throws InterruptedException {
    synchronized (gate) {
      while (sequentialLive && !stopped) {
        gate.wait();
      }
      parallelLive++;
    }
  }

  private void leaveParallel() {
    synchronized (gate) {
      parallelLive--;
      gate.notifyAll();
    }
  }

  private void enterSequential() throws TestExecutionException {
    synchronized (gate) {
      try {
        while ((parallelLive > 0 || sequentialLive) && !stopped) {
          gate.wait();
        }
        sequentialLive = true;
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new TestExecutionException(e);
      }
    }
  }

  private void leaveSequential() {
    synchronized (gate) {
      sequentialLive = false;
      gate.notifyAll();
    }
  }

  private void borrowWorker() throws InterruptedException {
    WorkerSlimPool current = workers;
    if (current != null) {
      current.borrow();
    }
  }

  private void releaseWorker() {
    WorkerSlimPool current = workers;
    if (current != null) {
      current.release();
    }
  }

  private void drainWorkers() {
    WorkerSlimPool current = workers;
    if (current != null) {
      current.drain();
    }
  }

  private void trimWorkers(int limit) {
    WorkerSlimPool current = workers;
    if (current != null) {
      current.trim(limit);
    }
  }

  private void shutdownWorkers() {
    WorkerSlimPool current = workers;
    workers = null;
    if (current != null) {
      current.drain();
    }
  }

  private void shutdownPool() {
    ExecutorService current = pool;
    if (current == null) {
      return;
    }
    current.shutdown();
    try {
      if (!current.awaitTermination(30, TimeUnit.SECONDS)) {
        current.shutdownNow();
      }
    } catch (InterruptedException e) {
      current.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }

  private static RunCoordinator noWait(RunCoordinator coordinator) {
    return new RunCoordinator() {
      @Override public boolean isNotStopped() { return coordinator.isNotStopped(); }
      @Override public void announceTotalTestsToRun(int toRun) { }
      @Override public TestSystem startTestSystem(WikiPageIdentity identity, List<TestPage> testPages) {
        return coordinator.startTestSystem(identity, testPages);
      }
      @Override public int announceTestStarted() { return coordinator.announceTestStarted(); }
      @Override public void waitForNoTestsInProgress() { }
      @Override public void reportException(Exception e) { coordinator.reportException(e); }
      @Override public boolean recoverFromTestSystemCrash() { return coordinator.recoverFromTestSystemCrash(); }
    };
  }
}
