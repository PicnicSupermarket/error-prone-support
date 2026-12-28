package tech.picnic.errorprone.bugpatterns;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.errorprone.bugpatterns.BugChecker;
import java.lang.reflect.Field;
import java.util.ServiceLoader;
import org.junit.jupiter.api.Test;
import org.junit.platform.commons.support.ReflectionSupport;

final class BugCheckerFlagsTest {
  @Test
  void flagsArePrefixedWithCheckName() throws Exception {
    for (BugChecker checker : ServiceLoader.load(BugChecker.class)) {
      for (Field field : checker.getClass().getDeclaredFields()) {
        if (field.getName().endsWith("_FLAG")) {
          assertThat(ReflectionSupport.tryToReadFieldValue(field, checker).get())
              .asString()
              .startsWith(checker.getClass().getSimpleName() + ':');
        }
      }
    }
  }
}
