# Title

InvalidJavaTimeConstant: flag nonexistent dates

# Body

`InvalidJavaTimeConstant` validates each argument in isolation, so it doesn't flag dates that never exist, such as 30 February:

```java
LocalDate.of(2023, 2, 30);
LocalDateTime.of(2023, Month.FEBRUARY, 29, 12, 0);
MonthDay.of(4, 31);
LocalDate.ofYearDay(2023, 366);
```

These calls are now flagged as well, just like `AlwaysThrows` already flags `LocalDate.parse("2023-02-30")`. If the year isn't constant, it's assumed to be a leap year, so `LocalDate.of(year, 2, 30)` is flagged, while `LocalDate.of(year, 2, 29)` isn't.

# Separate comment

This PR was created using Claude Code.

I didn't find real-world bugs of this kind: a public code search yielded only teaching code and tests that expect the exception. Such tests now need a suppression, as is already the case for e.g. `LocalDate.of(2023, 13, 1)`. So the main benefit is consistency. A TODO in `DateChecker` suggests similar validation for `java.util.Date`; I left that out, as `Date` rolls over rather than throws.
