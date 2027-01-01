# Follow-up to the upstream `refaster-overloads` change

Once Error Prone Support upgrades to an Error Prone release with the `refaster-overloads` change, `BigDecimalRules.BigDecimalValueOf` no longer matches `new BigDecimal(1)` and `new BigDecimal(2L)`, and `RefasterRulesTest` fails.
Fix: next to `before(double val)`, add two templates with the same body, `return new BigDecimal(val);`:
- `@BeforeTemplate BigDecimal before(int val)`
- `@BeforeTemplate BigDecimal before(long val)`
Tested in a copy: with these, all 78 `RefasterRulesTest` tests pass. The `@AfterTemplate` and test files need no changes.
