package agnesse.testrunner.run;

import agnesse.testrunner.WikiPageIdentity;
import agnesse.testsystems.ClassPath;
import agnesse.testsystems.TestPage;
import agnesse.testsystems.TestSystem;
import agnesse.testsystems.UnableToStartException;
import agnesse.testsystems.UnableToStopException;
import agnesse.testsystems.slim.TestingInterruptedException;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

/**
 * One Slim process per parallel worker slot. A slot reuses its process while
 * the next page has the same test-system descriptor and classpath.
 */
public final class WorkerSlimPool {
  private final Slot[] slots;
  private final BlockingQueue<Slot> free;
  private final ThreadLocal<Slot> held = new ThreadLocal<>();
  private volatile int active;
  private static final ThreadLocal<Boolean> recovering = ThreadLocal.withInitial(() -> false);

  public static boolean recovering() {
    return Boolean.TRUE.equals(recovering.get());
  }

  public WorkerSlimPool(int size) {
    int slotsToOpen = Math.max(1, size);
    this.slots = new Slot[slotsToOpen];
    this.free = new ArrayBlockingQueue<>(slotsToOpen);
    this.active = slotsToOpen;
    for (int i = 0; i < slotsToOpen; i++) {
      slots[i] = new Slot();
      free.add(slots[i]);
    }
  }

  public void borrow() throws InterruptedException {
    held.set(free.take());
    recovering.set(true);
  }

  public void release() {
    Slot slot = held.get();
    held.remove();
    recovering.remove();
    if (slot != null) {
      slot.dropIfDead();
      free.add(slot);
    }
  }

  public RunCoordinator coordinator(RunCoordinator inner) {
    return new PooledCoordinator(inner);
  }

  public void drain() {
    for (Slot slot : slots) {
      slot.discard();
    }
  }

  public synchronized void trim(int limit) {
    active = Math.max(1, Math.min(limit, slots.length));
    free.clear();
    for (int i = 0; i < slots.length; i++) {
      if (i >= active) {
        slots[i].discard();
      } else {
        free.add(slots[i]);
      }
    }
  }

  public void kill() {
    for (Slot slot : slots) {
      slot.kill();
    }
  }

  static DescriptorKey key(WikiPageIdentity identity, List<TestPage> pages) {
    return new DescriptorKey(identity, classPathOf(pages));
  }

  private static String classPathOf(List<TestPage> pages) {
    if (pages == null || pages.isEmpty()) {
      return "";
    }
    List<ClassPath> paths = new ArrayList<>();
    for (TestPage page : pages) {
      paths.add(page.getClassPath());
    }
    return new ClassPath(paths).toString();
  }

  record DescriptorKey(WikiPageIdentity identity, String classPath) {
    boolean matches(DescriptorKey other) {
      return other != null && identity.equals(other.identity) && classPath.equals(other.classPath);
    }
  }

  private final class PooledCoordinator implements RunCoordinator {
    private final RunCoordinator inner;

    private PooledCoordinator(RunCoordinator inner) {
      this.inner = inner;
    }

    @Override public boolean isNotStopped() { return inner.isNotStopped(); }
    @Override public void announceTotalTestsToRun(int toRun) { inner.announceTotalTestsToRun(toRun); }
    @Override public int announceTestStarted() { return inner.announceTestStarted(); }
    @Override public void waitForNoTestsInProgress() throws TestingInterruptedException {
      inner.waitForNoTestsInProgress();
    }
    @Override public void reportException(Exception e) { inner.reportException(e); }
    @Override public boolean recoverFromTestSystemCrash() { return true; }

    @Override
    public TestSystem startTestSystem(WikiPageIdentity identity, List<TestPage> testPages) {
      Slot slot = held.get();
      if (slot == null) {
        return inner.startTestSystem(identity, testPages);
      }
      return slot.obtain(identity, testPages, inner);
    }
  }

  private static final class Slot {
    private DescriptorKey key;
    private TestSystem system;

    synchronized TestSystem obtain(WikiPageIdentity identity, List<TestPage> pages, RunCoordinator coordinator) {
      DescriptorKey next = key(identity, pages);
      if (reusable(next)) {
        return new HeldTestSystem(this, system);
      }
      discard();
      system = coordinator.startTestSystem(identity, pages);
      key = next;
      if (system == null || !system.isSuccessfullyStarted()) {
        TestSystem failed = system;
        system = null;
        key = null;
        return failed;
      }
      return new HeldTestSystem(this, system);
    }

    private boolean reusable(DescriptorKey next) {
      return system != null && system.isSuccessfullyStarted() && next.matches(key);
    }

    synchronized void dropIfDead() {
      if (system != null && !system.isSuccessfullyStarted()) {
        kill();
      }
    }

    synchronized void discard() {
      TestSystem current = system;
      system = null;
      key = null;
      stop(current, false);
    }

    synchronized void kill() {
      TestSystem current = system;
      system = null;
      key = null;
      stop(current, true);
    }

    synchronized void release(TestSystem heldSystem) {
      if (system == heldSystem && !heldSystem.isSuccessfullyStarted()) {
        kill();
      }
    }

    synchronized void killHeld(TestSystem heldSystem) {
      if (system == heldSystem) {
        kill();
      } else if (heldSystem != null) {
        heldSystem.kill();
      }
    }

    private static void stop(TestSystem current, boolean forceKill) {
      if (current == null) {
        return;
      }
      if (forceKill || !current.isSuccessfullyStarted()) {
        current.kill();
        return;
      }
      try {
        current.bye();
      } catch (Exception e) {
        current.kill();
      }
    }
  }

  private static final class HeldTestSystem implements TestSystem {
    private final Slot slot;
    private final TestSystem inner;

    private HeldTestSystem(Slot slot, TestSystem inner) {
      this.slot = slot;
      this.inner = inner;
    }

    @Override public String getName() { return inner.getName(); }
    @Override public void start() throws UnableToStartException { }
    @Override public void runTests(TestPage pageToTest) throws agnesse.testsystems.TestExecutionException {
      inner.runTests(pageToTest);
    }
    @Override public boolean isSuccessfullyStarted() { return inner.isSuccessfullyStarted(); }
    @Override public void addTestSystemListener(agnesse.testsystems.TestSystemListener listener) {
      inner.addTestSystemListener(listener);
    }

    @Override
    public void bye() throws UnableToStopException {
      slot.release(inner);
    }

    @Override
    public void kill() {
      slot.killHeld(inner);
    }
  }
}
