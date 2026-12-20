package agnesse.responders.run;

/** Runs descendant tests and mutants. {@code ?suite} leaves mutants out. */
public class MutantsResponder extends SuiteResponder {
  @Override
  protected boolean includeMutants() {
    return true;
  }
}
