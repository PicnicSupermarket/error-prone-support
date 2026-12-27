package tech.picnic.errorprone.refasterrules;

import static com.google.errorprone.refaster.ImportPolicy.STATIC_IMPORT_ALWAYS;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.InstanceOfAssertFactories.throwable;
import static org.assertj.core.api.InstanceOfAssertFactories.type;

import com.google.errorprone.refaster.Refaster;
import com.google.errorprone.refaster.annotation.AfterTemplate;
import com.google.errorprone.refaster.annotation.BeforeTemplate;
import com.google.errorprone.refaster.annotation.Repeated;
import com.google.errorprone.refaster.annotation.UseImportPolicy;
import org.assertj.core.api.AbstractThrowableAssert;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import tech.picnic.errorprone.refaster.annotation.OnlineDocumentation;

/**
 * Refaster rules related to AssertJ assertions over expressions that may throw a {@link Throwable}
 * subtype.
 *
 * <p>For reasons of consistency we prefer {@link
 * org.assertj.core.api.Assertions#assertThatThrownBy} over static methods for specific exception
 * types. This preference is enforced by {@link
 * tech.picnic.errorprone.bugpatterns.AssertJThrowableAssertion}.
 */
@OnlineDocumentation
final class AssertJThrowingCallableRules {
  private AssertJThrowingCallableRules() {}

  /**
   * Prefer {@link org.assertj.core.api.AbstractAssert#isInstanceOf} over more contrived
   * alternatives.
   */
  static final class AssertThatThrownByIsInstanceOf<T extends Throwable> {
    @BeforeTemplate
    void before(ThrowingCallable shouldRaiseThrowable, Class<T> type) {
      Refaster.anyOf(
          assertThatThrownBy(shouldRaiseThrowable).asInstanceOf(throwable(type)),
          assertThatThrownBy(shouldRaiseThrowable).asInstanceOf(type(type)));
    }

    @AfterTemplate
    @UseImportPolicy(STATIC_IMPORT_ALWAYS)
    void after(ThrowingCallable shouldRaiseThrowable, Class<T> type) {
      assertThatThrownBy(shouldRaiseThrowable).isInstanceOf(type);
    }
  }

  /**
   * Prefer {@link AbstractThrowableAssert#hasMessage(String, Object...)} over less efficient
   * alternatives.
   */
  // XXX: Drop this rule in favour of a generic Error Prone check that flags `String.format(...)`
  // arguments to a wide range of format methods.
  static final class AbstractThrowableAssertHasMessage {
    @BeforeTemplate
    AbstractThrowableAssert<?, ? extends Throwable> before(
        AbstractThrowableAssert<?, ? extends Throwable> throwableAssert,
        String message,
        @Repeated Object parameters) {
      return throwableAssert.hasMessage(message.formatted(parameters));
    }

    @AfterTemplate
    AbstractThrowableAssert<?, ? extends Throwable> after(
        AbstractThrowableAssert<?, ? extends Throwable> throwableAssert,
        String message,
        @Repeated Object parameters) {
      return throwableAssert.hasMessage(message, parameters);
    }
  }

  /**
   * Prefer {@link AbstractThrowableAssert#withFailMessage(String, Object...)} over less efficient
   * alternatives.
   */
  // XXX: Drop this rule in favour of a generic Error Prone check that flags `String.format(...)`
  // arguments to a wide range of format methods.
  static final class AbstractThrowableAssertWithFailMessage {
    @BeforeTemplate
    AbstractThrowableAssert<?, ? extends Throwable> before(
        AbstractThrowableAssert<?, ? extends Throwable> throwableAssert,
        String newErrorMessage,
        @Repeated Object args) {
      return throwableAssert.withFailMessage(newErrorMessage.formatted(args));
    }

    @AfterTemplate
    AbstractThrowableAssert<?, ? extends Throwable> after(
        AbstractThrowableAssert<?, ? extends Throwable> throwableAssert,
        String newErrorMessage,
        @Repeated Object args) {
      return throwableAssert.withFailMessage(newErrorMessage, args);
    }
  }

  /** Prefer {@code throwableAssert.cause().isSameAs(expected)} over deprecated alternatives. */
  // XXX: This rule changes the `Throwable` against which subsequent assertions are made.
  static final class AbstractThrowableAssertCauseIsSameAs {
    @BeforeTemplate
    @SuppressWarnings("deprecation" /* This deprecated API usage will be rewritten. */)
    AbstractThrowableAssert<?, ? extends Throwable> before(
        AbstractThrowableAssert<?, ? extends Throwable> throwableAssert, Throwable expected) {
      return throwableAssert.hasCauseReference(expected);
    }

    @AfterTemplate
    AbstractThrowableAssert<?, ?> after(
        AbstractThrowableAssert<?, ? extends Throwable> throwableAssert, Throwable expected) {
      return throwableAssert.cause().isSameAs(expected);
    }
  }
}
