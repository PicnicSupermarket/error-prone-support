# `RefasterParameterReuse`: design notes

Branch: `sschroevers/refaster-parameter-reuse-check`, based on `origin/master`.

## What it does

The check compares, for each `@AfterTemplate` parameter, the number of uses with
that in each `@BeforeTemplate`. It warns on the after-template parameter if any
before-template uses it less often. It has no fix: the author must choose.

```java
// Flagged: `value` is evaluated once before, twice after.
@BeforeTemplate
String before(String value) {
  return value.repeat(2);
}

@AfterTemplate
String after(String value) {
  return value + value;
}
```

Not flagged: equal or fewer uses; a before-template parameter annotated
`@NotMatches(RequiresComputation.class)`.

## Is it worth it?

Yes, modestly. On `origin/master` it reports 12 parameters in 12 rules, all of
which do evaluate an argument more often. New rules will trigger it
rarely, perhaps once a year (an estimate from the current hit rate of about 1%),
but the check is small, and reviewers easily miss this.

The check compares symbols rather than names, as a template may call a statically
imported method with the same name as a parameter.

## Decisions

**Location: a new `BugChecker` in `error-prone-guidelines`,** next to the other
checks on Refaster rules.
- Extending `RefasterMethodParameterOrder`, `RefasterRuleModifiers` or
  `RefasterAnyOfUsage`: rejected. Those are about style and have automatic fixes;
  this is about behaviour and needs its own name to be suppressed by.
- `error-prone-cross-check`: rejected. It inspects code that rules are applied to,
  not the definitions of rules.

**Opt-out: `@SuppressWarnings("RefasterParameterReuse")`** on the parameter,
method or rule, next to the `XXX` comment that states the caveat. This needs no
code, and constrains nothing.
- Accepting any `XXX` comment: rejected. The check can't tell what a comment is
  about, so an unrelated one would hide a hit.
- Requiring `@NotMatches(RequiresComputation.class)`: not required, as caveats
  are documented only. If present, it does count as handled, because the rule
  then doesn't match such arguments. No rule on `master` benefits.
- Other constraints don't count.

**Precision.**
- `Refaster.anyOf`: the alternative with the fewest uses counts. Without this, 4 of
  the 12 hits are missed. It can't occur in an after-template.
- Several before-templates: one with fewer uses suffices.
- Parameters that a before-template doesn't declare: Refaster rejects such rules.
  Declared but unused counts as zero uses; no rule does this.
- Lambdas: a use in a lambda counts once. Stated in an `XXX` comment.
- Conditional branches: uses are added up, which could yield a false positive. No
  current rule is affected. Stated in the same comment.
- `@Repeated` and `@Placeholder`: each mention counts once, on both sides. No
  special handling needed.

**Existing hits: the check is off in the `self-check` profile,** with an `XXX`
comment in `pom.xml`, as warnings there fail the build. To enable it, document
the rules, suppress the warning on all twelve, and drop the flag.

## Limitations

- Only counts are compared, not evaluation order.
