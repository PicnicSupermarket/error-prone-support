# Picnic's Error Prone Contrib

This project provides a plugin containing a collection of [Error
Prone][error-prone] checks.

## How to contribute

Contributions are more than welcome! Below we list tasks that are on our TODO
list. If you have others ideas/plans, feel free to file an issue or open a pull
request.

### Building

See the main [readme][main-readme].

### Contribution guidelines

See our [contributing guidelines][main-contributing].

### Our wishlist

We expect the following tasks to help improve the quality of this open source
project:

- Document how to apply patches.
- Merge the `website` branch, which generates a documentation page for each
  check and Refaster rule collection.
- Add non-Java file formatting support, like we have internally at Picnic.
  (I.e., somehow open-source that stuff.)

### BugChecker extension ideas

The following is a list of checks we'd like to see implemented:

- A check that flags members of the "JDK Unsafe" signature group of the
  [Forbidden API Checker][forbidden-apis] that Error Prone's own checks do not
  cover, such as `Calendar` and `GregorianCalendar` creation, the display name
  methods of `Charset`, `Locale` and `TimeZone`, and
  `DateTimeFormatter.ofLocalized{Date,DateTime,Time}`. One fix could make use
  of the platform default explicit, and another could replace it.
- A check that replaces fully qualified types in Javadoc `@link` references
  with simple types, where this does not introduce ambiguity.
- A check that simplifies array expressions. It would replace empty array
  expressions of the form `new int[] {}` with `new int[0]`. Statements of the
  form `byte[] arr = new byte[] {'c'};` would be shortened to
  `byte[] arr = {'c'};`.
- A check that replaces expressions of the form
  `String.format("some prefix %s", arg)` with more efficient string
  concatenation, unless `arg` may be `Formattable`. (To be considered once we
  support rules that apply only to performance-sensitive code.)
- A check that replaces single-character strings passed to
  `StringBuilder#append`, `String#indexOf` and similar methods with `char`s.
- A check that drops the `Locale` argument from `String.format` and similar
  calls if the format string contains only `%s`, `%b`, `%c`, `%h`, `%n` and
  `%%` specifiers, unless an argument may be `Formattable`.
- A check that replaces `String.replaceAll` with `String.replace` if the first
  argument is certainly not a regular expression.
- A check that replaces `new Random().someMethod()` calls with
  `ThreadLocalRandom.current().someMethod()` calls, to avoid creating and
  seeding a new instance.
- A check that drops `this.` from `this.someMethod()` calls and which
  optionally does the same for fields, if no ambiguity arises.
- A check that replaces `Integer.valueOf` calls with `Integer.parseInt` or vice
  versa in order to prevent auto (un)boxing, and likewise for other number
  types.
- An extension of `TimeZoneUsage` that also flags `Year`, `YearMonth`,
  `MonthDay`, `InstantSource` and `java.time.chrono` methods which implicitly
  consult the system clock.
- A check that flags method references to methods whose erased signature
  mentions a type that is inaccessible from the referencing class, and replaces
  them with a lambda expression. Such code compiles, but fails with an
  `IllegalAccessError` at runtime.
- A Guava-specific check that flags `ImmutableMultimap` as a declared type, as
  its documentation recommends `ImmutableListMultimap` or
  `ImmutableSetMultimap` instead.
- A Spring-specific check that drops the `required` attribute from
  `@RequestParam` annotations when the `defaultValue` attribute is also
  specified.
- A Spring-specific check that flags public methods without a method security
  annotation (`@Secured`, `@PreAuthorize`, etc.) in classes where other public
  methods have one.
- An Immutables-specific check that replaces
  `checkState`/`IllegalStateException` usages inside a `@Value.Check`-annotated
  method with `checkArgument`/`IllegalArgument`, since the method is invoked
  when a caller attempts to create an immutable instance.
- An SLF4J-specific check that drops or adds a trailing dot from log messages,
  as applicable.

[error-prone]: https://errorprone.info
[forbidden-apis]: https://github.com/policeman-tools/forbidden-apis
[main-contributing]: ../CONTRIBUTING.md
[main-readme]: ../README.md
