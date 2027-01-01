# Report Refaster matches that yield invalid statements without a fix

`Refaster` reports a match without its fix if both hold:

1. The matched expression's value is unused: its parent is an
   `ExpressionStatementTree` (this includes `for` initializers and updates, and
   rules of `switch` statements), or a lambda expression with a `void` function
   type.
2. The replacement, parsed as an expression, is not a valid statement, as told by
   `TreeInfo#isExpressionStatement`. That is the test javac itself applies to
   statements (`JavacParser`) and to the bodies of `void` lambdas (`Attr`).

The message says why, as in `JUnitMethodDeclaration#reportMethodRenameBlocker`:

```
[Refaster Rule] TimeRules.DurationZero: Refactoring opportunity (but note that `Duration.ZERO` is not a valid statement)
```

The check name, link, severity and position are unchanged. This is decided when
the description is augmented; `applyMatches` is unchanged.

- A match without a fix claims no range, so a smaller match inside it is still
  reported with its fix. Both are then reported: they are separate findings.
- If several rules match the same code, then each match without a fix is reported,
  also next to one with a fix.
- In patch mode a description without fixes changes nothing.
- `RefasterRuleCollection` crashed on descriptions without a fix. It now locates
  matches by their position, so unexpected ones without a fix are reported, too. A
  rule with only such matches is reported as untested.
- A replacement of multiple lines (e.g. a text block) is split by javac: the source
  line is printed after the message's first line. That's cosmetic.
- Refaster may suggest code that cannot be parsed (`new ArrayList<<captured
  wildcard>>(list)`). Parser errors are discarded, as they would otherwise fail
  the compilation.

Statement templates are unaffected: they match statements, whose parent is a
block. Matches of rules without an `@AfterTemplate` are reported as before.

## Rejected alternatives

- Skipping such matches silently: hides the opportunity.
- `UnusedReturnValueMatcher#isReturnValueUnused` for (1): also true for member references with
  a `void` function type, of which the replacement can be valid, and ignores
  assignments and increments. Not shorter.
- `ASTHelpers#isVoidType`: also accepts `java.lang.Void`, so it would drop
  fixes in a `Callable<Void>`.
- `ASTHelpers#targetType`: `null` for statements, but in other contexts too.
- `SuggestedFixes#compilesWithFix`: recompiles for each match; our instructions
  forbid it.
- Inspecting the `@AfterTemplate`: Error Prone doesn't expose it, and for a
  template such as `return str;` the answer depends on the match.
- Testing the replacement's text (ends in `)`): wrong for `a + b()`.
- Fixing `ExpressionTemplate#replace` upstream instead: decided against in favour
  of this check. An `XXX` comment suggests contributing similar logic.
- A fix per rule: at least 22 rules, and nothing stops the 23rd.

## Cost

`TreePath#getPath` walks the compilation unit once per match;
`ExpressionTemplate#replace` already does so for every match. Compiling a file
of which every statement is matched (minimum of 12 runs each, noisy machine;
measured when such matches were still skipped, so before the last changes):

| Matches in the file | Without | With    |
| ------------------- | ------- | ------- |
| 100                 | 34 ms   | 40 ms   |
| 1000                | 0.85 s  | 1.20 s  |
| 3000                | 7.13 s  | 10.57 s |

So: no cost for files without matches, well under 0.1 ms per match in a file with
100 matches, and noticeable only in files with a thousand or more matches, which
are slow already.

## Integration tests

For Checkstyle, Metrics and Prometheus, the changes and warnings are exactly as
expected, and none of the warnings is one of the new ones. So this change has no
effect there, and doesn't show the new message in practice either.

The scripts themselves fail on this machine, on tests of those projects:

- Metrics (`InstrumentedExecutorServiceTest`) and Prometheus (`HTTPServerTest`):
  these also fail without Error Prone Support.
- Checkstyle: its Byte Buddy version and a GUI test library don't support JDK 25.
  Not verified without Error Prone Support.

For Metrics and Prometheus, the warnings were therefore collected with
`-Dmaven.test.failure.ignore=true`. The Checkstyle run predates the last commit,
which only drops a redundant check.

## Surviving mutant

Pitest swaps two of the `false` arguments of `ErrorProneParser#newParser`. That
changes nothing, so no `XXX` comment was added.
