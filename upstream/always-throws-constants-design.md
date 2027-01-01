# Detecting calls that always throw for constant arguments

**Recommendation**: extend `AlwaysThrows` one API at a time, only where wrong calls demonstrably survive. Start with `MessageFormat.format` (implemented). No generic mechanism, no Error Prone Support check.

## What upstream covers

- `AlwaysThrows`: `parse(CharSequence)` on 12 `java.time` types (not with a `DateTimeFormatter`), `ByteString.fromHex`, `UUID.fromString`, `Instant` plus/minus month- or year-based `Period`s, duplicate `ImmutableMap`/`ImmutableBiMap` keys.
- `InvalidJavaTimeConstant`: factories and `with*`/`at*` methods of 8 `java.time` types. It checks each argument separately, so misses `LocalDate.of(2023, 2, 30)`.
- `InvalidPatternSyntax`, `InvalidZoneId` (not `ZoneOffset`), `InvalidTimeZoneID`, `DuplicateMapKeys` (`Map.ofEntries`).
- `FormatString` and friends: `String.format`-style strings, not `MessageFormat`.
- As warnings: `DistinctVarargsChecker` (duplicates in `Set.of`/`Map.of`), `StringCharset`.

Constants include concatenations and `static final` fields. No exemption exists for tests that expect the exception; users suppress those.

## Evidence

I evaluated constant calls in ~598,000 public files (3,000 source jars, 29 cloned projects, the JDK and more), then searched public code by regex. Limits: parse-only, so no type attribution and only same-file constants.

| Candidate | Public calls | Real defects | Verdict |
| --- | --- | --- | --- |
| `MessageFormat.format` | 715 | 0 here, but regex search found **21 in 7 repositories** | **Add**: `{}` instead of `{0}`, nearly always while logging or throwing, so the original error is lost |
| Dates such as 30 February | ~5,500 | 0; only teaching code and tests | **Add** (implemented as a second PR), for consistency with `parse`; a TODO in `DateChecker` asks for the same validation |
| Guava `Range.open(x, x)` | 13 | 0; 1 public exercise | Wait for evidence |
| `URI`, number parsing, `BigDecimal`, `BigInteger`, date and number format patterns | ~13,000 | 0 | No: the first run finds these |
| `Enum.valueOf` | 272 | 0; 3 false positives | No |
| `Charset.forName`, `Currency.getInstance` | ~490 | 0; 17 deliberate lookups of absent charsets | No: JVM-dependent |
| `appendPattern` | 119 | 0; 1 false positive (`]` closing a section opened by an earlier call) | No: depends on the receiver |
| `parse` with formatter, `ZoneOffset`, `Duration`, `MediaType`, `HostAndPort`, `HexFormat`, `Base64`, `substring`, `charAt`, `Splitter`, capacities | varies | 0; 1 false positive | No |

Not evaluated: `List.of(null)` (a nullness concern) and `CacheBuilder`.

## Mechanism

Add a constant to the `AlwaysThrows.Api` enum: a matcher plus a validator. Generic reflection over an allowlist saves a few lines per API, but can't express partially constant calls such as `MessageFormat.format(CONSTANT, variable)`, and a maintainer already tried to remove this check's one reflective call. `VALIDATORS` only suits `parse(CharSequence)`.

The compiler's JDK evaluates the call. A newer JDK may accept more (`{0,dtf_date}` is valid on JDK 25, not on 21), which can only cause a false negative, unless code runs on a newer JDK than the one that compiled it. For third-party APIs the risk is larger, as Error Prone's own version of the library decides: the scanner wrongly reported a `HostAndPort.fromString` call in Guava's own tests for this reason. Pattern validity didn't depend on the locale for 25 patterns in 1,158 locales.

## Upstream's stance

Positive about individual APIs: `UUID.fromString` was requested in #3006 ("I like that!") and proposed in #3012 ("LGTM", but the maintainers had already added it themselves). I found no discussion of a generic mechanism.

## Found along the way

Invalid `ByteString.fromHex` arguments are reported as failing with a **`NullPointerException`**: since c391bae493, `Throwables.getCauseAs(e.getCause(), …)` unwraps one level too many, so the check throws `null`. Reproduced in a scratch test. This is untested upstream, and worth a separate PR.
