package agnesse.slim.test;

/** Ends this Slim process so a suite can prove worker recovery. */
public class ProcessCrash {
  public void crash() {
    Runtime.getRuntime().halt(1);
  }
}
