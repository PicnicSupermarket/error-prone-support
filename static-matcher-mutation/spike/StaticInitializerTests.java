package eps;

import java.util.List;
import java.util.Properties;
import org.pitest.classpath.CodeSource;
import org.pitest.coverage.CoverageDatabase;
import org.pitest.mutationtest.build.TestPrioritiser;
import org.pitest.mutationtest.build.TestPrioritiserFactory;

/**
 * Runs all tests of a class against each of its mutants: coverage attributes a static initializer,
 * and the methods that it calls, to the first test that loads the class.
 */
public final class StaticInitializerTests implements TestPrioritiserFactory {
  @Override
  public TestPrioritiser makeTestPrioritiser(
      Properties props, CodeSource code, CoverageDatabase coverage) {
    return mutation -> List.copyOf(coverage.getTestsForClass(mutation.getClassName()));
  }

  @Override
  public String description() {
    return "Static initializer test selection";
  }
}
