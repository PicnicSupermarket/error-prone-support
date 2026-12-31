package tech.picnic.errorprone.refaster.test;

/** Code to test the Refaster rules from {@link MatchInWrongMethodRules}. */
final class MatchInWrongMethodRulesTest implements RefasterRuleCollectionTestCase {
  /*
   *  ERROR: The following matches unexpectedly occurred in method `testWrongName`:
   *  - Rule `StringIsEmpty` matches on line 6, while it should match in a method named `testStringIsEmpty`.
   *  - Rule `StringIdentity` matches on line 7, while it should match in a method named `testStringIdentity`.
   *  - Rule `StringIsEmpty` matches on line 8, while it should match in a method named `testStringIsEmpty`.
   *  - Rule `StringIsEmpty` matches on line 9, while it should match in a method named `testStringIsEmpty`.
   */
  boolean testWrongName() {
    "foo".isEmpty();
    "bar".intern();
    "baz".isEmpty();
    return "qux".isEmpty();
  }

  String testStringIdentity() {
    return "foo";
  }
}
