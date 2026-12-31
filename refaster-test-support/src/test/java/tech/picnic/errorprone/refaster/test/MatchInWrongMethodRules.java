package tech.picnic.errorprone.refaster.test;

import com.google.errorprone.refaster.annotation.AfterTemplate;
import com.google.errorprone.refaster.annotation.BeforeTemplate;

/** Refaster rule collection to validate reporting of a match occurring in an unexpected place. */
final class MatchInWrongMethodRules {
  private MatchInWrongMethodRules() {}

  static final class StringIsEmpty {
    @BeforeTemplate
    boolean before(String str) {
      return str.equals("");
    }

    @AfterTemplate
    boolean after(String str) {
      return str.isEmpty();
    }
  }

  static final class StringIdentity {
    @BeforeTemplate
    String before(String str) {
      return str.intern();
    }

    @AfterTemplate
    String after(String str) {
      return str;
    }
  }
}
