package tech.picnic.errorprone.refaster.runner;

import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;
import static com.google.errorprone.BugPattern.SeverityLevel.SUGGESTION;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;

import com.google.errorprone.refaster.annotation.AfterTemplate;
import com.google.errorprone.refaster.annotation.BeforeTemplate;
import java.util.ArrayList;
import java.util.List;
import tech.picnic.errorprone.refaster.annotation.Description;
import tech.picnic.errorprone.refaster.annotation.OnlineDocumentation;
import tech.picnic.errorprone.refaster.annotation.Severity;

/** An example rule collection used to test {@link CodeTransformers} and {@link Refaster}. */
final class FooRules {
  private FooRules() {}

  /** A simple rule for testing purposes, lacking any custom annotations. */
  static final class StringOfSizeZeroRule {
    @BeforeTemplate
    boolean before(String str) {
      return str.toCharArray().length == 0;
    }

    @AfterTemplate
    boolean after(String str) {
      return str.isEmpty();
    }
  }

  /**
   * A simple rule for testing purposes, matching the same set of expressions as {@link
   * StringOfSizeZeroRule}, but producing a larger replacement string.
   */
  static final class StringOfSizeZeroVerboseRule {
    @BeforeTemplate
    boolean before(String str) {
      return str.toCharArray().length == 0;
    }

    @AfterTemplate
    boolean after(String str) {
      return str.length() + 1 == 1;
    }
  }

  /**
   * A simple rule for testing purposes, matching expressions that enclose those matched by {@link
   * StringOfSizeZeroRule}, but having a different severity.
   */
  @Severity(WARNING)
  static final class StringOfSizeNonZeroRule {
    @BeforeTemplate
    @SuppressWarnings({
      "java:S1940" /* Matches must enclose those of `StringOfSizeZeroRule`. */,
      "NotEqualTo" /* Matches must enclose those of `StringOfSizeZeroRule`. */,
      "z-key-to-resolve-AnnotationUseStyle-and-TrailingComment-check-conflict"
    })
    boolean before(String str) {
      return !(str.toCharArray().length == 0);
    }

    @AfterTemplate
    boolean after(String str) {
      return !str.isEmpty();
    }
  }

  /** A simple rule for testing purposes, having several custom annotations. */
  @Description("A custom description about matching single-char strings")
  @OnlineDocumentation
  @Severity(WARNING)
  static final class StringOfSizeOneRule {
    @BeforeTemplate
    boolean before(String str) {
      return str.toCharArray().length == 1;
    }

    @AfterTemplate
    boolean after(String str) {
      return str.length() == 1;
    }
  }

  /** A simple rule for testing purposes, replacing a method invocation with its receiver. */
  static final class StringInternRule {
    @BeforeTemplate
    String before(String str) {
      return str.intern();
    }

    @AfterTemplate
    String after(String str) {
      return str;
    }
  }

  /** A simple rule for testing purposes, lacking an {@link AfterTemplate}. */
  static final class StringHashCodeRule {
    @BeforeTemplate
    int before(String str) {
      return str.hashCode();
    }
  }

  /**
   * A simple rule for testing purposes, for which Refaster suggests code that cannot be parsed if
   * {@code T} is a captured wildcard.
   */
  static final class ListCopyOfRule<T> {
    @BeforeTemplate
    List<T> before(List<T> list) {
      return List.copyOf(list);
    }

    @AfterTemplate
    List<T> after(List<T> list) {
      return new ArrayList<T>(list);
    }
  }

  /** A nested class with annotations that are inherited by the Refaster rules contained in it. */
  @Description("A custom subgroup description")
  @OnlineDocumentation("https://example.com/rule/${topLevelClassName}#${nestedClassName}")
  @Severity(ERROR)
  static final class ExtraGrouping {
    private ExtraGrouping() {}

    /** A simple rule for testing purposes, inheriting custom annotations. */
    static final class StringOfSizeTwoRule {
      @BeforeTemplate
      boolean before(String str) {
        return str.toCharArray().length == 2;
      }

      @AfterTemplate
      boolean after(String str) {
        return str.length() == 2;
      }
    }

    /** A simple rule for testing purposes, overriding custom annotations. */
    @Description("A custom description about matching three-char strings")
    @OnlineDocumentation("https://example.com/custom")
    @Severity(SUGGESTION)
    static final class StringOfSizeThreeRule {
      @BeforeTemplate
      boolean before(String str) {
        return str.toCharArray().length == 3;
      }

      @AfterTemplate
      boolean after(String str) {
        return str.length() == 3;
      }
    }
  }
}
