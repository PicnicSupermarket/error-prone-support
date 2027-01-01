# Title

AlwaysThrows: flag `MessageFormat.format` calls with an invalid pattern

# Body

`MessageFormat.format` throws an `IllegalArgumentException` if its pattern is invalid. A common mistake is to use SLF4J-style `{}` placeholders instead of `{0}`:

```java
throw new IllegalStateException(MessageFormat.format("Unhandled stage {}", stage));
```

Tests easily miss this, as such calls often build a log or exception message. The problem being reported is then masked by an unrelated exception.

This covers item 1 of #6113 for direct `MessageFormat.format` calls; the other items and delegating methods are out of scope.

# Separate comment

This PR was created using Claude Code.

A regex search of public code finds at least 27 such calls across 10 repositories. Some examples:

- [Apache Jackrabbit Oak](https://github.com/apache/jackrabbit-oak/blob/53daed7de228e55922f59f594c1c5452ef07ab4c/oak-segment-tar/src/main/java/org/apache/jackrabbit/oak/segment/scheduler/LockBasedScheduler.java#L316-L319): after too many failed attempts an `IllegalArgumentException` is thrown instead of the intended `CommitFailedException`.
- [Apache Linkis](https://github.com/apache/linkis/blob/2ad51412e54efc7b44ef61dbca7f53591782fcba/linkis-computation-governance/linkis-client/linkis-cli/src/main/java/org/apache/linkis/cli/application/interactor/job/common/LogRetriever.java#L139-L141): `curLogIdx={}` makes building a log message throw, which ends the log retrieval loop.
- [Open-RSC](https://github.com/Open-RSC/Core-Framework/blob/cad72a88873ecdcec19026888c83f66e123f6f04/server/src/com/openrsc/server/service/PlayerService.java#L109-L115): the `catch` block for a failed save itself throws, so the original exception is lost and the retry bookkeeping is skipped.
- [Starwhale](https://github.com/star-whale/starwhale/blob/336b5876fbaabd2f1fe4b5ea2adc6744cd47b260/server/controller/src/main/java/ai/starwhale/mlops/schedule/impl/k8s/log/RunLogOfflineCollectorK8S.java#L64-L67): the `ApiException` is replaced by an `IllegalArgumentException`.

[This Sourcegraph search](https://sourcegraph.com/search?q=context:global%20lang:java%20count:200%20%5CbMessageFormat%5C.format%5C%28%5Cs%2A%22%5B%5E%22%5D%2A%5C%7B%5C%7D&patternType=regexp) (no login needed) lists calls whose pattern contains `{}`, including these four; a few of its hits are commented out or in test data.
