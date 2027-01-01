# Title

Support AssertJ in `DistinctVarargsChecker`

# Body

Many AssertJ assertions ignore duplicate arguments. For example, this assertion in Flink's `DefaultSchedulerTest` is meant to verify that a vertex was deployed twice, but also passes if it was deployed only once:

```java
assertThat(deployedExecutionVertices).contains(executionVertexId, executionVertexId);
```

Flag duplicate arguments to such assertions, as is already done for Truth. Also flag them for the few assertions that always fail if there are duplicates, such as `containsExactly` on maps. No fix is suggested, because the author may have intended to use another assertion, such as `containsExactlyInAnyOrder`.

# Separate comment

This PR was created using Claude Code.

I scanned 27 open-source projects that use AssertJ. The check would flag 55 calls, all to one of four methods: `contains` (24), `containsOnly` (19), `hasMessageContainingAll` (10) and `containsKeys` (2). The other 39 methods are included for completeness; I can trim the list if you prefer.

Some examples:

- [Apache Flink](https://github.com/apache/flink/blob/bd81ebebc6c121b496e44220bbd8a94420d12136/flink-runtime/src/test/java/org/apache/flink/runtime/scheduler/DefaultSchedulerTest.java#L345-L349): meant to verify that a vertex is deployed twice after a restart, but passes if it was deployed once.
- [Apache Iceberg](https://github.com/apache/iceberg/blob/06b44ea4e290e3a109ebafeee6c2daa5b6c6d8d9/core/src/test/java/org/apache/iceberg/mumbling/TestMumblingBitmap.java#L572): `contains(0, 0, 0, 0, 1, 0, 0, 0, 1)` passes for any array that contains a 0 and a 1.
- [Spring Boot](https://github.com/spring-projects/spring-boot/blob/f92bec5ab820fa1a8792bcae369f93748d67206e/buildpack/spring-boot-buildpack-platform/src/test/java/org/springframework/boot/buildpack/platform/io/InspectedContentTests.java#L80-L82): a SHA-256 digest is compared using `contains`, which ignores the order and number of bytes.
- Mockito passes `"-> at "` to `hasMessageContainingAll` multiple times. This is the least clear-cut case.

[This Sourcegraph search](https://sourcegraph.com/search?q=context:global%20lang:java%20count:200%20%28contains%5C%28executionVertexId%2C%20executionVertexId%5C%29%7Cdescriptors%5C%28%5C%29%5C%29%5C.contains%5C%280%2C%200%2C%20%29&patternType=regexp) (no login needed) shows the Flink and Iceberg calls, plus copies of the former in RefactoringMiner's test data.

The methods were selected by reading AssertJ's source code, and by comparing the outcome of the assertions with and without duplicate arguments for many small inputs, using AssertJ 3.17.2 through 4.0.0-M1.

Custom assertions may reuse AssertJ's method names with other semantics. For example, `containsOnly` in Trino's `QueryResultAssert` does consider duplicates. The more generic method names are therefore matched only on subtypes of `EnumerableAssert`, rather than on all subtypes of `Assert`.

As for the other methods covered by this check, arguments are compared by source text. Calls such as `contains(newId(), newId())` are therefore flagged as well, as discussed in #4544. None of the 55 calls are of this kind.
