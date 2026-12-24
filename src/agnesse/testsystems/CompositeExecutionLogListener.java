package agnesse.testsystems;

import java.util.LinkedList;
import java.util.List;

public class CompositeExecutionLogListener implements ExecutionLogListener {

  private final List<ExecutionLogListener> listeners = new LinkedList<>();

  public final synchronized void addExecutionLogListener(ExecutionLogListener listener) {
    listeners.add(listener);
  }

  public final synchronized List<ExecutionLogListener> listeners() {
    return List.copyOf(listeners);
  }

  @Override
  public synchronized void commandStarted(ExecutionContext context) {
    for (ExecutionLogListener listener : listeners)
      listener.commandStarted(context);
  }

  @Override
  public synchronized void stdOut(String output) {
    for (ExecutionLogListener listener : listeners)
      listener.stdOut(output);
  }

  @Override
  public synchronized void stdErr(String output) {
    for (ExecutionLogListener listener : listeners)
      listener.stdErr(output);
  }

  @Override
  public synchronized void exitCode(int exitCode) {
    for (ExecutionLogListener listener : listeners)
      listener.exitCode(exitCode);
  }

  @Override
  public synchronized void exceptionOccurred(Throwable e) {
    for (ExecutionLogListener listener : listeners)
      listener.exceptionOccurred(e);
  }
}
