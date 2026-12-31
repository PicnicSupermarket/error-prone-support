package tech.picnic.errorprone.refaster.test;

/** Code to test the Refaster rules from {@link MatchInWrongMethodRules}. */
final class MatchInWrongMethodRulesTest implements RefasterRuleCollectionTestCase {
  boolean testWrongName() {
    "foo".equals("");
    "bar".intern();
    return "baz".equals("");
  }

  String testStringIdentity() {
    return "foo".intern();
  }
}
