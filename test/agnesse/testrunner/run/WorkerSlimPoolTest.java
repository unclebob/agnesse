package agnesse.testrunner.run;

import agnesse.testrunner.WikiPageIdentity;
import agnesse.testsystems.ClassPath;
import agnesse.testsystems.TestPage;
import agnesse.testsystems.TestSystem;
import agnesse.testsystems.TestSystemListener;
import agnesse.wiki.PathParser;
import agnesse.wiki.WikiPage;
import agnesse.wiki.WikiPageUtil;
import agnesse.wiki.fs.InMemoryPage;
import org.junit.Test;

import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class WorkerSlimPoolTest {
  @Test
  public void aSlotReusesALiveSystemForTheSameDescriptor() throws Exception {
    WorkerSlimPool pool = new WorkerSlimPool(1);
    CountingCoordinator coordinator = new CountingCoordinator();
    WikiPage page = page("TestA", "body");
    WikiPageIdentity identity = new WikiPageIdentity(page);
    List<TestPage> pages = List.of(page(page, "main"));

    pool.borrow();
    TestSystem first = pool.coordinator(coordinator).startTestSystem(identity, pages);
    first.bye();
    TestSystem second = pool.coordinator(coordinator).startTestSystem(identity, pages);
    second.bye();
    pool.release();
    pool.drain();

    assertEquals(1, coordinator.starts.get());
    assertEquals(1, coordinator.byes.get());
    assertTrue(WorkerSlimPool.key(identity, pages).matches(WorkerSlimPool.key(identity, pages)));
  }

  @Test
  public void aSlotStartsAFreshSystemWhenTheClasspathChanges() throws Exception {
    WorkerSlimPool pool = new WorkerSlimPool(1);
    CountingCoordinator coordinator = new CountingCoordinator();
    WikiPage page = page("TestA", "body");
    WikiPageIdentity identity = new WikiPageIdentity(page);

    pool.borrow();
    pool.coordinator(coordinator).startTestSystem(identity, List.of(page(page, "main"))).bye();
    pool.coordinator(coordinator).startTestSystem(identity, List.of(page(page, "extra"))).bye();
    pool.release();
    pool.drain();

    assertEquals(2, coordinator.starts.get());
    assertEquals(2, coordinator.byes.get());
  }

  @Test
  public void aDeadSystemIsReplacedOnTheNextPage() throws Exception {
    WorkerSlimPool pool = new WorkerSlimPool(1);
    CountingCoordinator coordinator = new CountingCoordinator();
    WikiPage page = page("TestA", "body");
    WikiPageIdentity identity = new WikiPageIdentity(page);
    List<TestPage> pages = List.of(page(page, "main"));

    pool.borrow();
    TestSystem first = pool.coordinator(coordinator).startTestSystem(identity, pages);
    coordinator.last.die();
    first.bye();
    TestSystem second = pool.coordinator(coordinator).startTestSystem(identity, pages);
    assertTrue(second.isSuccessfullyStarted());
    second.bye();
    pool.release();
    pool.kill();

    assertEquals(2, coordinator.starts.get());
    assertTrue(coordinator.kills.get() >= 1);
  }

  @Test
  public void trimAndDrainStopIdleSystems() throws Exception {
    WorkerSlimPool pool = new WorkerSlimPool(2);
    CountingCoordinator coordinator = new CountingCoordinator();
    WikiPage page = page("TestA", "body");
    WikiPageIdentity identity = new WikiPageIdentity(page);
    List<TestPage> pages = List.of(page(page, "main"));

    pool.borrow();
    pool.coordinator(coordinator).startTestSystem(identity, pages).bye();
    pool.release();
    pool.borrow();
    pool.coordinator(coordinator).startTestSystem(identity, pages).bye();
    pool.release();

    pool.trim(1);
    pool.drain();
    pool.kill();

    assertEquals(2, coordinator.starts.get());
    assertEquals(2, coordinator.byes.get());
    assertFalse(WorkerSlimPool.recovering());
  }

  @Test
  public void startWithoutABorrowedSlotGoesStraightToTheCoordinator() throws Exception {
    WorkerSlimPool pool = new WorkerSlimPool(1);
    CountingCoordinator coordinator = new CountingCoordinator();
    WikiPage page = page("TestA", "body");

    TestSystem started = pool.coordinator(coordinator).startTestSystem(new WikiPageIdentity(page), List.of(page(page, "main")));

    assertSame(coordinator.last, started);
    assertEquals(1, coordinator.starts.get());
    pool.coordinator(coordinator).announceTotalTestsToRun(1);
    pool.coordinator(coordinator).announceTestStarted();
    pool.coordinator(coordinator).waitForNoTestsInProgress();
    pool.coordinator(coordinator).reportException(new Exception("x"));
    assertTrue(pool.coordinator(coordinator).isNotStopped());
    assertTrue(pool.coordinator(coordinator).recoverFromTestSystemCrash());
  }

  @Test
  public void poolHelpersCoverFailedStartsAndIdleRelease() throws Exception {
    WorkerSlimPool pool = new WorkerSlimPool(0);
    WikiPage wiki = page("TestA", "body");
    WikiPageIdentity identity = new WikiPageIdentity(wiki);
    WikiPage other = page("TestB", "!define COMMAND_PATTERN {other}\n");

    pool.release();
    assertEquals("", WorkerSlimPool.key(identity, List.of()).classPath());
    assertEquals("", WorkerSlimPool.key(identity, null).classPath());
    WorkerSlimPool.DescriptorKey key = WorkerSlimPool.key(identity, List.of(page(wiki, "main")));
    assertFalse(key.matches(null));
    assertFalse(key.matches(WorkerSlimPool.key(new WikiPageIdentity(other), List.of(page(other, "main")))));
    assertFalse(key.matches(WorkerSlimPool.key(identity, List.of(page(wiki, "extra")))));

    CountingCoordinator failing = new CountingCoordinator();
    failing.failStart = true;
    pool.borrow();
    assertEquals(null, pool.coordinator(failing).startTestSystem(identity, List.of(page(wiki, "main"))));
    failing.failStart = false;
    failing.deadStart = true;
    TestSystem dead = pool.coordinator(failing).startTestSystem(identity, List.of(page(wiki, "main")));
    assertFalse(dead.isSuccessfullyStarted());
    pool.release();

    CountingCoordinator coordinator = new CountingCoordinator();
    pool.borrow();
    TestSystem held = pool.coordinator(coordinator).startTestSystem(identity, List.of(page(wiki, "main")));
    held.start();
    held.runTests(page(wiki, "main"));
    held.addTestSystemListener(null);
    assertEquals("slim", held.getName());
    coordinator.last.die();
    pool.release();
    pool.borrow();
    TestSystem again = pool.coordinator(coordinator).startTestSystem(identity, List.of(page(wiki, "main")));
    pool.drain();
    again.kill();
    pool.release();

    CountingCoordinator exploding = new CountingCoordinator();
    exploding.throwOnBye = true;
    pool.borrow();
    pool.coordinator(exploding).startTestSystem(identity, List.of(page(wiki, "main"))).bye();
    pool.release();
    pool.drain();
    pool.kill();
    pool.trim(0);
  }

  private static WikiPage page(String name, String content) throws Exception {
    WikiPage root = InMemoryPage.makeRoot("RooT", new Properties());
    return WikiPageUtil.addPage(root, PathParser.parse(name), content);
  }

  private static TestPage page(WikiPage wiki, String path) {
    return new TestPage() {
      @Override public String getHtml() { return ""; }
      @Override public String getVariable(String variable) { return wiki.getVariable(variable); }
      @Override public String getFullPath() { return wiki.getName(); }
      @Override public ClassPath getClassPath() { return new ClassPath(path, ":"); }
      @Override public String getContent() { return ""; }
      @Override public String getName() { return wiki.getName(); }
    };
  }

  private static final class CountingCoordinator implements RunCoordinator {
    private final AtomicInteger starts = new AtomicInteger();
    private final AtomicInteger byes = new AtomicInteger();
    private final AtomicInteger kills = new AtomicInteger();
    private FakeSystem last;
    private boolean failStart;
    private boolean deadStart;
    private boolean throwOnBye;

    @Override public boolean isNotStopped() { return true; }
    @Override public void announceTotalTestsToRun(int toRun) { }
    @Override public int announceTestStarted() { return 0; }
    @Override public void waitForNoTestsInProgress() { }
    @Override public void reportException(Exception e) { }

    @Override
    public TestSystem startTestSystem(WikiPageIdentity identity, List<TestPage> testPages) {
      starts.incrementAndGet();
      if (failStart) {
        return null;
      }
      last = new FakeSystem(byes, kills);
      last.throwOnBye = throwOnBye;
      if (!deadStart) {
        last.startOk();
      }
      return last;
    }
  }

  private static final class FakeSystem implements TestSystem {
    private final AtomicInteger byes;
    private final AtomicInteger kills;
    private boolean started;
    private boolean throwOnBye;

    private FakeSystem(AtomicInteger byes, AtomicInteger kills) {
      this.byes = byes;
      this.kills = kills;
    }

    private void startOk() { started = true; }
    private void die() { started = false; }

    @Override public String getName() { return "slim"; }
    @Override public void start() { started = true; }
    @Override public void bye() {
      started = false;
      byes.incrementAndGet();
      if (throwOnBye) {
        throw new RuntimeException("bye failed");
      }
    }
    @Override public void kill() { started = false; kills.incrementAndGet(); }
    @Override public void runTests(TestPage pageToTest) { }
    @Override public boolean isSuccessfullyStarted() { return started; }
    @Override public void addTestSystemListener(TestSystemListener listener) { }
  }
}
