# Title

DefaultCharset: handle `PrintStream` constructors

# Body

In the following code `DefaultCharset` flags only `out.toString()`. If the default charset isn't UTF-8, then applying the suggested UTF-8 fix there corrupts non-ASCII text, as the bytes are then written and read using different charsets:

```java
var out = new ByteArrayOutputStream();
new PrintStream(out).print("é");
out.toString();
```

The check already flags the `PrintWriter` constructors that use the default charset. This change adds their `PrintStream` counterparts:

- `new PrintStream(os)` -> `new PrintStream(os, false, UTF_8)`
- `new PrintStream(os, autoFlush)` -> `new PrintStream(os, autoFlush, UTF_8)`
- `new PrintStream(file)` -> `new PrintStream(new FileOutputStream(file), false, UTF_8)`
- `new PrintStream(fileName)` -> `new PrintStream(new FileOutputStream(fileName), false, UTF_8)`

Unlike for `PrintWriter`, the last two don't use the `PrintStream(File, Charset)` and `PrintStream(String, Charset)` constructors, because those throw `IOException` rather than just `FileNotFoundException`. The suggested fixes require Java 10 or higher.

A `PrintStream` that wraps another `PrintStream` isn't flagged, because since JDK 18 it inherits the charset of the wrapped stream.

# Separate comment

This PR was created using Claude Code. The issue was found by running Error Prone on a sample file with calls that depend on the default locale, charset or time zone.

To estimate the impact, I searched the source JARs of 799 open-source artifacts (97,038 Java files) for `new PrintStream(`, and ran the check on the matching files, except for five artifacts that did not compile standalone. It reports 71 `PrintStream` hits, of which about 56 look useful.

Some examples of public code that writes through such a `PrintStream` and reads the bytes back as UTF-8, which corrupts non-ASCII text if the default charset is a different one (such as on Windows before JDK 18):

- [Apache Amoro](https://github.com/apache/amoro/blob/08e5ecdc98069b9a960ba6989948ffb1c8f3b83e/amoro-ams/src/main/java/org/apache/amoro/server/terminal/TerminalSessionContext.java#L357-L362): a stack trace, including exception messages, is printed in the default charset and decoded as UTF-8.
- [Orienteer](https://github.com/OrienteerBAP/Orienteer/blob/4529f9d7fcbf5f7fd66d6ce8c74170b19d3e7eff/orienteer-devutils/src/main/java/org/orienteer/devutils/ODBConsoleEngine.java#L74-L81): the output of a database console command is written in the default charset and decoded as UTF-8.
- [qStudio](https://github.com/timestored/qstudio/blob/4b284b500ea1ebf00eb0893d7f5fc9a948525a1a/qstudio/src/main/java/com/timestored/misc/CmdRunner.java#L56-L62): the output of an external process is re-encoded in the default charset and decoded as UTF-8.

[This Sourcegraph search](https://sourcegraph.com/search?q=context:global%20lang:java%20count:200%20new%20PrintStream%5C%28%5Cw%2B%5C%29%3B%28.%7C%5Cn%29%7B0%2C250%7D%5Cw%2B%5C.toString%5C%28%28StandardCharsets%5C.UTF_8%7CUTF_8%7C%22UTF-%3F8%22%29&patternType=regexp) (no login needed) lists code that wraps a stream in a `PrintStream` and shortly after calls `toString` with UTF-8. Not every hit matters; some only print ASCII.

As with the existing fixes, switching to UTF-8 can backfire if the default charset is a different one and the other side isn't updated as well:

- The bytes are decoded by code that isn't flagged, such as `sb.append(out)` or an `OutputStream` that itself decodes using the default charset. This applies to 15 of the 71 hits.
- `-XepOpt:DefaultCharset:ByteArrayOutputStreamToString=false` is set, so that `out.toString()` isn't flagged.

`PrintWriter`s and `OutputStreamWriter`s that wrap a `PrintStream` also inherit its charset since JDK 18, but are still flagged. I left that as-is.

#6435 adds support for method references. Whichever PR lands second should add `PRINT_STREAM` and `PRINT_STREAM_OUTPUTSTREAM` to the matcher introduced there, so that `PrintStream::new` is flagged, too.
