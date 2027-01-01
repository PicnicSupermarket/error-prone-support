# Title

DefaultLocale: properly handle `MessageFormat.format`

# Body

`DefaultLocale` interprets `MessageFormat.format` patterns as `java.util.Formatter` format strings. (The existing tests use `"%d"`, which `MessageFormat` prints as-is.) As a result:

```java
MessageFormat.format("{0,number}", o); // Locale-dependent, but not flagged.
MessageFormat.format("{0}", 42);       // Locale-dependent, but not flagged.
MessageFormat.format("{0}%", s);       // Not locale-dependent, but flagged.
```

The suggested fix is also incorrect. It yields `new MessageFormat(p, Locale.ROOT).format(a, b)`, but the instance method isn't variadic. With one argument this throws a `ClassCastException`, unless that argument is an array. With more it doesn't compile or, if the first is a `String`, resolves to the static method, which then uses that argument as the pattern.

With this change the pattern is parsed using `MessageFormat`, and variadic arguments are wrapped in an `Object[]`. Calls are flagged if a constant pattern specifies an explicit format, or references an argument whose static type is a number or date. Both issues are fixed together, as better detection would otherwise cause more broken fixes to be suggested.

# Separate comment

This PR was created using Claude Code. The issue was found by running Error Prone on a sample file with calls that depend on the default locale, charset or time zone.

Some examples of public code where the locale-dependent formatting of numbers is unintended:

- [JSONassert](https://github.com/skyscreamer/JSONassert/blob/e81c16c59ce0860f97a65d871589ab2337370c4b/src/main/java/org/skyscreamer/jsonassert/ArrayValueMatcher.java#L208-L209): from index 1000 onwards the JSON path in failure messages reads like `a[1,000]` (in an English locale).
- [Autopsy](https://github.com/sleuthkit/autopsy/blob/cb3dacdcad67abe7cf863c74f10dcdb8e25a5c21/Core/src/org/sleuthkit/autopsy/datamodel/BlackboardArtifactNode.java#L277): a `long` database ID is logged with grouping separators, such as `1,234,567`, so that it can't be searched for.

[This Sourcegraph search](https://sourcegraph.com/search?q=context:global%20lang:java%20count:200%20MessageFormat%5C.format%5C%28%5Cs%2A%22%5B%5E%22%5D%2A%5BIi%5D%5BDd%5D%3D%5C%7B0%5C%7D%5B%5E%22%5D%2A%22%5Cs%2A%2C%5Cs%2A%5B%5Cw.%5D%2B%5C.get%5Cw%2AId%5C%28%5C%29%5C%29&patternType=regexp) (no login needed) lists calls that format an ID this way, currently in Autopsy.

#6534 adds a test that expects `MessageFormat.format("%d", 42)` to be flagged, so whichever PR lands second needs to change `"%d"` to `"{0}"` there, and `.format(42)` to `.format(new Object[] {42})` in the expected fix.
