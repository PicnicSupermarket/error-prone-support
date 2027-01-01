Some examples of such calls in public code:

- [Apache Flink](https://github.com/apache/flink/blob/bd81ebebc6c121b496e44220bbd8a94420d12136/flink-runtime/src/test/java/org/apache/flink/runtime/scheduler/DefaultSchedulerTest.java#L345-L349): meant to verify that a vertex is deployed twice after a restart, but passes if it was deployed once.
- [Apache Iceberg](https://github.com/apache/iceberg/blob/06b44ea4e290e3a109ebafeee6c2daa5b6c6d8d9/core/src/test/java/org/apache/iceberg/mumbling/TestMumblingBitmap.java#L572): `contains(0, 0, 0, 0, 1, 0, 0, 0, 1)` passes for any array that contains a 0 and a 1.
- [Spring Boot](https://github.com/spring-projects/spring-boot/blob/f92bec5ab820fa1a8792bcae369f93748d67206e/buildpack/spring-boot-buildpack-platform/src/test/java/org/springframework/boot/buildpack/platform/io/InspectedContentTests.java#L80-L82): a SHA-256 digest is compared using `contains`, which ignores the order and number of bytes.

[This Sourcegraph search](https://sourcegraph.com/search?q=context:global%20lang:java%20count:200%20%28contains%5C%28executionVertexId%2C%20executionVertexId%5C%29%7Cdescriptors%5C%28%5C%29%5C%29%5C.contains%5C%280%2C%200%2C%20%29&patternType=regexp) (no login needed) shows the Flink and Iceberg calls, plus copies of the former in RefactoringMiner's test data.
