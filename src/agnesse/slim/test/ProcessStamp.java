package agnesse.slim.test;

import java.util.concurrent.atomic.AtomicInteger;

/** Records how many fixtures this Slim process has constructed. */
public class ProcessStamp {
  private static final AtomicInteger constructed = new AtomicInteger();
  private final int id = constructed.incrementAndGet();

  public int id() {
    return id;
  }

  public long pid() {
    return ProcessHandle.current().pid();
  }

  public String sleep(int millis) throws InterruptedException {
    Thread.sleep(millis);
    return "slept";
  }
}
