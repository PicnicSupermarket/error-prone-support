Some examples of public code where the locale-dependent formatting of numbers is unintended:

- [JSONassert](https://github.com/skyscreamer/JSONassert/blob/e81c16c59ce0860f97a65d871589ab2337370c4b/src/main/java/org/skyscreamer/jsonassert/ArrayValueMatcher.java#L208-L209): from index 1000 onwards the JSON path in failure messages reads like `a[1,000]` (in an English locale).
- [Autopsy](https://github.com/sleuthkit/autopsy/blob/cb3dacdcad67abe7cf863c74f10dcdb8e25a5c21/Core/src/org/sleuthkit/autopsy/datamodel/BlackboardArtifactNode.java#L277): a `long` database ID is logged with grouping separators, such as `1,234,567`, so that it can't be searched for.

[This Sourcegraph search](https://sourcegraph.com/search?q=context:global%20lang:java%20count:200%20MessageFormat%5C.format%5C%28%5Cs%2A%22%5B%5E%22%5D%2A%5BIi%5D%5BDd%5D%3D%5C%7B0%5C%7D%5B%5E%22%5D%2A%22%5Cs%2A%2C%5Cs%2A%5B%5Cw.%5D%2B%5C.get%5Cw%2AId%5C%28%5C%29%5C%29&patternType=regexp) (no login needed) lists calls that format an ID this way, currently in Autopsy.
