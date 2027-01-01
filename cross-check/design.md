# Cross-check: design

Goal: run all checks and Refaster rules on each other's test code, and on
generated variations of it. Fail if one crashes, or suggests a fix that yields
code that does not compile.

## Decisions

1. A new, regular, published Maven module; nothing special-cased.
2. Test code as regular class path resources, extracted unconditionally (see
   "Seeds"). Surefire tests don't scan the project's sources.
3. Known faults in a literal list, each with a reason; stale entries fail.
4. Runs like the integration tests, not in the default build. No separate
   mechanism for changed checks.
5. No randomized fuzzer and no new dependency. Scorecard's fuzzing annotation
   becomes `not-supported`, together with the CI job.

## Location

`error-prone-cross-check`, package `tech.picnic.errorprone.crosscheck`.

- `src/main`: the engine, with one public entry point (`CrossCheck`). It only
  depends on Error Prone and Guava, so other Error Prone plugins can use it too.
- `src/test`: the run against EPS, its known errors, and the engine's tests.

The module needs the libraries that the test code of the other modules uses on
its class path, and the `test-jar`s of `error-prone-contrib` and
`error-prone-guidelines`. That costs about 30 `provided`/`test` dependencies. Those that
others pull in aren't declared: if one disappears, the test programs that use it
no longer compile, which the test reports.

Rejected:

- In `error-prone-contrib`: it can't depend on `error-prone-guidelines` and
  `error-prone-experimental`, and its test class path is that of its users.
- In `error-prone-test-helpers`-like upstream code: possible later, once proven.
- A script or Maven plugin: more code, and no debugger or known-errors diff.

## Seeds

The code that tests embed: what they pass to `CompilationTestHelper` and
`BugCheckerRefactoringTestHelper`, and Refaster's `*TestInput.java` and
`*TestOutput.java` files. `CrossCheckTest#loadTestPrograms` reads both from the
class path:

- The Refaster files are test resources, so the `test-jar`s contain them as is.
- The arguments of `addSourceLines` and `addInputLines` are extracted by
  `documentation-support`'s `DocumentationGenerator`, a `javac` plugin that both
  modules already use. For test code it now writes its JSON files to
  `target/test-classes/docs` instead of `target/docs`, so that they're also part
  of the `test-jar`. Those were already built and published for all modules; that
  of `error-prone-contrib` grows from 272 to 451 kB. Main JARs don't change.

This works in each of the build's variants: with `mvn test`, dependencies on a
`test-jar` resolve to `target/test-classes`. IntelliJ does likewise, but whether
it passes `<testCompilerArgument>` on wasn't verified; if not, run
`mvn test-compile` first.

The cross-check requires a clean build: the JSON files are written when a test is
compiled, so an incremental build could miss some, or use outdated ones.

The origin of a fault is the name of the JSON file, and thus of the test class.
It isn't the location within the source file, as that would put absolute paths in
the published `test-jar`s.

### What the extractor lost

Of the 158 programs embedded in the tests of `error-prone-contrib`,
`error-prone-guidelines` and `error-prone-experimental`, it skipped 13, as the
website doesn't show them: 12 without a `// BUG: Diagnostic` comment, and one of
which the expected output equals the input. (An earlier version of this document
says 65 of 424. Most of the others are in modules that don't run the plugin.) Dropping
both filters fixes this. The website can apply them itself.

The plugin also splits Refaster files into fragments per rule, which don't
compile by themselves. That doesn't matter: the whole files are on the class
path.

### What is no longer used

| Code | Programs | Faults lost | Names lost |
| --- | --- | --- | --- |
| Other files in `src/test`, such as helper classes | 10 | 0 | 0 |
| Tests of `error-prone-utils` | 29 | 19 | 0 |
| Tests of `error-prone-experimental` | 2 | 12 | 0 |
| Tests of `refaster-support` | 12 | 4 | 0 |
| Tests of `documentation-support`, `refaster-runner` and others | about 30 | 0 | 0 |

(769 faults before, 734 now, with the same 218 names. The 35 lost faults are of
checks that are on the list of known faults, and are still found in other code.)

`error-prone-utils` can't run the plugin, as the plugin depends on it: for
`SourceCode`, in `RefasterRuleCollectionTestExtractor`. That module defines no
checks: its tests define small ones, to test utility methods.

`error-prone-experimental` does define a check, `MethodReferenceUsage`, which is
run on all other test code. The module could run the plugin too, but that takes
some 25 lines of POM for two programs that reveal nothing else.

### Not used: main code and clean test code

**The embedded test code suffices as input.** Adding all main code and all test
code outside of string literals gives 82 more expressions to vary, next to some
5,000, and no additional faults. That code is clean: the build already applies
all checks to it, so it has little left that a check or rule flags. Test code
contains, by design, something to flag for every check and rule.

This was measured, as regular code could be a richer basis for the variations,
with a prototype that reads the code of all modules (302 files, of which 300
compile once some 20 dependencies are added to the POM):

| Input, with all variations | Expressions varied | Faults | Time |
| --- | --- | --- | --- |
| Embedded code | about 5,000 | 740 | 420 s |
| Main code (196 files) | 76, in 15 files | 0 | |
| Test code outside of string literals (104 files) | 6, in 3 files | 0 | 59 s for both |
| Both, with the extended tests and changed rules of `refaster-mutation-testing` | 88 | 0 | |

Only expressions *that a check or rule flags* are varied, as is the case for
method arguments within them. The code around a flagged expression doesn't
matter, apart from the names in scope: the templates give each the same context.
Varying *all* values instead yields no fault either, in the 208 files that were
processed before that run was stopped.

The extended Refaster tests of `refaster-mutation-testing` (e65c4ca97) yield the
same 769 faults as those of `master` (in the setup from before the test code was
loaded from the class path), both with `master`'s rules and with that branch's.
Varying flagged statements too adds the same two names as on `master`. So they
don't change the choice.

### Not used: transplanting

To exploit richer code, a variation must put flagged expressions in *its*
contexts, or the reverse. A prototype did so: it replaces random expressions by
others of a compatible type. Names that are found only that way:

| Flagged embedded expressions are put in | Names | Not found otherwise | Rounds | Time |
| --- | --- | --- | --- | --- |
| Main code and clean test code | 90 | 4 | 2.5 | 37 min |
| Other embedded code | 134 | 18 | 3 | 65 min |

The reverse, putting arbitrary expressions in flagged embedded code:

| These come from | Names | Not found otherwise | Rounds | Time |
| --- | --- | --- | --- | --- |
| Main code and clean test code | 23 | 9 | 8 | about 40 min |
| Other embedded code | 56 | 10 | 4 | 38 min |

(The machine was heavily loaded: a round took about as long as the complete
cross-check.) So even for this, main code and clean test code aren't the better basis.
The faults are real, but have few causes.

It takes over 200 lines, where the module's main code now has 430. Each round
doubles the running time, and the outcome is random, whereas the list of known
faults must match exactly. That's not worth it.

### Rejected ways to load the code

- Scanning `../*/src/test`, as before: works only in a checkout, and needs 75
  lines that parse the tests.
- A `<testResource>` that copies `*Test.java` files to the class path: covers all
  modules, but needs those 75 lines and some 10 lines per POM, and publishes test
  sources. An earlier version did this. It failed the regular build, as
  Checkstyle ignores the `<includes>` of such a block: it scanned the entire
  checkout.
- A test sources JAR: an additional published artifact, which doesn't exist until
  Maven's `package` phase, so that neither `mvn test` nor an IDE resolves it.
- Constants from the `test-jar`'s class files: needs a library to parse those,
  and code to map constants to test programs.
- Writing the JSON files to the main class path: these would end up in the
  published main JARs.

`addOutputLines` was dropped after measuring: it yields no additional findings,
and with `expectUnchanged()` it doesn't contain a complete program.

## What counts as a fault

- A check that throws an exception.
- A fix that can't be applied, as it overlaps itself.
- A fix that yields code that doesn't compile.
- A test program that doesn't compile. There are none on `master`, so this
  guards against a class path or extraction that silently went bad.

All are reported as a `Fault`: the check's or rule's name, the test, and the
first compilation error, which shows the resulting code.

The fixes of one check or rule for one file are first applied together, as
nearly all are fine. If that fails, they're verified one by one. Fixes of
different checks aren't combined: another check's fix may then replace the
broken one, such that a fault comes and goes with unrelated changes. Verifying
every fix by itself takes four times as long (13,041 fixes; 895 s versus 240 s),
and halving instead of going one by one takes more code but no less time.

Known faults are listed by check or rule name, each group with a reason. An
entry without faults fails the test. Rejected: pairs of a name and an error
code (most entries need several, and the codes say less than the reason does),
and annotations on rules (they'd need a runtime API for test-only information).

Many AssertJ rules yield an assertion of another type. That breaks code that
assigns the assertion to a variable, or invokes a type-specific method on it;
both are rare. Those rules are exempted by error message, not name,
such that other faults in the same rules are still found. The regular expression
only matches mismatches between assertion types: an argument of the wrong type
is reported.

Invalid code can crash `javac` while it tries to recover from an error. No fix on
`master` does this, but 4 of 2112 synthetic broken fixes do, and 45 of 2112
inside a conditional.
As `javac` reports the error before it crashes, `Compilation` ignores crashes
after an error. Catching the exception where fixes are applied is as short, but
reports only `AssertionError`, and doesn't cover the creation of variations.
Skipping the analysis of code that can't be parsed, as we did before, has become
superfluous: both ways yield the same 769 faults, and it saved only 4% of the CPU
time spent on analysis (42 of 1069 s).

## Variations

There are three variations of each program. The first two apply one template to
every expression *for which a check or rule reports something*. `$` is the
expression, `T` its type.

| Template | What it tests |
| --- | --- |
| `new Object() { T v = $; T v() { return v; } }.v()` | The replacement is assignable to the original type, without the original context's type inference. |
| `new Object() { T v; { $.hashCode(); } T v() { return v; } }.v()` | The replacement can be a receiver: it isn't primitive, and has a type of its own. |

The third combines the second template with `true ? $ : null` for the arguments
of method invocations within those expressions; see "Conditional arguments".

The result of the first two templates has the original type, so that nested
expressions can be varied at once, and it's a primary expression, so that errors
point at their cause. It's also a method invocation, as many flagged expressions
are statements, such as `assertThat(1).isEqualTo(null);`. Earlier versions ended
in `.v`, which isn't a statement, so those weren't varied. This reveals faults in
two more checks. The method isn't called `m`,
as that would hide the enclosing methods of many tests.

`T` is what `javac` would infer for `var`: `getClass()` has type
`Class<capture of ? extends A>`, which only `Class<? extends A>` can express.

The code around an expression also encloses that around any nested expression,
even if both start or end at the same position; otherwise errors are attributed
to the wrong expression. Without that explicit order the result is right only by
luck, as checks report enclosing expressions both before and after nested ones.

Not every expression can be moved: constants in `switch` labels and annotations,
variables that aren't effectively final, generic methods. Rather than describing
those rules, the generator asks the compiler: it excludes the expression that
most closely precedes each error, and tries again. If there is none, it excludes
the first expression.

An error may also precede its cause: `list.remove(true ? 0 : null)` selects
`remove(Object)`, after which `javac` reports the enclosing invocation. Then
some valid expressions before the cause are excluded too. Of the 12,004
expressions of the third variation that are valid by themselves, 459 are lost
this way (the first two variations: 9 and 7 of 4,121). Earlier versions gave up
if no expression preceded the error. That lost 542, among which everything after
such an error. Rejected: also excluding the expression that follows each error.
That loses the faults of two rules, and 283 more expressions of the first two
variations.

Which expressions to vary was measured, in names of faulty checks and rules:

| Varied | Names |
| --- | --- |
| None: the original code | 12 |
| All values | 37 |
| Reported expressions | 96 (102 with the original code) |
| Only outermost / innermost reported expressions | 7 / 2 fewer |

Varying *everything* finds less, as surrounding variations stop rules from
matching. It does find four names that are now missed.
Combining both strategies isn't worth the code and time.

(Measured before expressions with captured types were varied. With those, 218
names are found; nearly all additional ones are AssertJ rules that
yield another assertion type.)

Only values are varied, as some checks report a method selector or a class.
Varying those yields code that can't be parsed, whose errors also exclude the
expressions around it.

Rejected templates, all measured on the complete set:

- A statement, `$;`: finds 24 checks and rules with one cause, that is to be
  fixed centrally in the `Refaster` check. Add the template
  `new Object() { T v; { $; } T v() { return v; } }.v()` together with that fix.
- A cast, `(T) $`: 56 more names, as casts remove inference. Noise.
- `true ? $ : null` for *reported expressions*: crashes `javac` (119 times),
  takes 30 minutes of CPU time, and finds only artificial faults. (For their
  *arguments* it's useful; see below.)
- `switch` with `yield`: one cause, in Refaster itself.
- String concatenation, `!`, comments, several levels of nesting: nothing new,
  or only by-design differences, at up to three times the cost.

### Conditional arguments

The third variation also varies the arguments of method invocations within
reported expressions: each becomes `true ? $ : null`. It reveals no additional
names now, but makes the test code's arguments more diverse for future checks and
rules.

| Measured on `5660afc18` | Faults | Names | Run time, 4 threads |
| --- | --- | --- | --- |
| Two variations | 570 | 218 | 288 and 365 s |
| Conditional arguments added as a third | 769 | 218 | 344 and 369 s |
| Conditional arguments instead of the second | | 208 | |

- No false reports among the 173 faults with a conditional.
- About 35 lines in `src/main`, and at most 20% more time. (The run times are
  of two pairs of runs on a busy laptop.)

Also tried, and rejected:

- An assignment, `T v; v = $`, as argument: finds 55 more Refaster rules, all
  due to one bug in Error Prone 2.54.0, which is fixed upstream (7319779d2b) but
  not yet released.
- Comparing the syntax trees before and after a fix: finds one more case of that
  same bug, and nothing else.
- Also constructor arguments, receivers and binary operands: no new faults that
  matter. Bodies of lambda expressions: three rules, and one `javac` crash.
- Conditionals instead of the second variation: loses 10 names, as a conditional
  stops some rules from matching.
- A conditional also for arguments that are reported themselves, which now get
  the second template: no new names and 36 faults fewer, in 285 instead of 191 s
  (one run each).

## Rejected: a random generator, and mutation of tokens

See `research-tools.md`. No existing tool generates valid, typed code that uses
Guava, Reactor, JUnit and so on, and that's what triggers checks: a check for
`Flux#flatMap` does nothing with code that doesn't call it. The test code does,
by definition, for each check and rule.

## `javac` options

Compilation tasks are created by Error Prone's own `TestCompilations`, which adds
the options that Error Prone requires. (Here they have no influence on the
output.) This class is new in Error Prone 2.54.0, but `refaster-runner` on
`master` already doesn't compile against older versions, so using it doesn't
affect the website's compatibility overview.

We only add the module exports and the empty `-processorpath`. Without the
latter, peak memory use rises from 2.5 to 6.6 GB. `-parameters` and `-Xmaxerrs`
have no influence.

## Limitations

Not detected:

- Faults in code that runs only with non-default Error Prone flags, as options
  passed by tests are ignored.
- Changes of behaviour, and fixes that only break in combination, or only by
  themselves: the fixes of a check are first applied together. (Applying them
  one by one yields the same faults on `master`.)
- Problems of which the trigger isn't in the test code or the templates.
  Rare or absent there: labels, `synchronized`, `assert`, `yield`, record
  patterns, compound assignments, shifts, module declarations. As an experiment,
  a 60-line file with such syntax, up to JDK 25, was put through all checks. It
  revealed no new faults, so it wasn't added.
- Interactions with code to which checks do not object; see "Variations".
- Static imports that clash with a member of the class: each program only
  contains the names that its test needs.
- Refaster matches that overlap with another match: Refaster reports only one.
- Fixes that keep triggering the same check.
- Crashes that occur only if a type isn't loaded yet: all checks share a
  compilation.
- New faults in checks and rules that are on the list of known faults.

## What it would have found in the past

Of 20 historical EPS bugs that a reviewer put back, without the tests added with
their fixes, it finds **none**. For 19, the
code that triggers the bug (`null`, a raw type, a type variable, a name clash)
is in no other test. Once it is, the engine reports 15, finds 2 that the list of
known faults hides, and misses 1; 1 is unproven. The last of the 20 is the crash
on a type that isn't loaded.

So past bugs are no argument for this module. Its value is that a trigger in one
check's test is also used against all others. That yields the 218 names found on
`master`, and makes each unusual test case that's added count for all checks.

Rejected, as measured by the same reviewer:

- Also varying the receiver and arguments of reported invocations, with the
  first two templates: finds 1 of the 20, no real faults on `master`, and 4 false
  ones.
- Casting those to a type with wildcards: finds 0 of the 20, one real fault on
  `master`, and the same 4 false ones.
- Reporting fixes that conflict only with each other: 1 harmless report.
- Running each check by itself on two small programs: finds the crash on a type
  that isn't loaded, and nothing else.

## When it runs

A separate job in `integration-tests.yml`: on each push to `master`, and on
`/integration-test` comments. It isn't an `integration-tests/*.sh` script, as
those patch and validate an external project, in two dependent jobs.

A regular build skips the test, as the system property `cross-check` isn't set.

The test also fails if the regular expression matches no check or rule that
flags any test code: a typo, or `mvn test`, would otherwise look like a success.
