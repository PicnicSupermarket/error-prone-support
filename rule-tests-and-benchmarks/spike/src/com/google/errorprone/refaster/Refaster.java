package com.google.errorprone.refaster;
import java.util.*;
/** Runtime replacement of Refaster's utility methods: `anyOf` picks the alternative chosen by the test. */
public class Refaster {
  public static int[] choice = {};      // chosen alternative per call, in call order
  public static List<Integer> sizes = new ArrayList<>();
  @SafeVarargs public static <T> T anyOf(T... e) {
    int i = sizes.size(); sizes.add(e.length);
    return e[i < choice.length ? choice[i] : 0];
  }
  /** Lazy counterpart of `anyOf`, for use in a `switch`. */
  public static int pick(int n) { int i = sizes.size(); sizes.add(n); return i < choice.length ? choice[i] : 0; }
  public static <T> T emitCommentBefore(String c, T t) { return t; }
  public static void emitComment(String c) {}
  @SuppressWarnings("unchecked") public static <T> T[] asVarargs(T t) {
    // A template passes a @Repeated parameter once; use it as a single vararg.
    T[] r = (T[]) java.lang.reflect.Array.newInstance(t == null ? Object.class : boxedBase(t.getClass()), 1); r[0] = t; return r;
  }
  private static Class<?> boxedBase(Class<?> c) { return c; }
  public static class Unsupported extends RuntimeException { Unsupported(String m) { super(m); } }
  public static <T> Class<T> clazz() { throw new Unsupported("Refaster.clazz"); }
  public static <T> boolean isInstance(Object o) { throw new Unsupported("Refaster.isInstance"); }
  public static <T> T[] newArray(int n) { throw new Unsupported("Refaster.newArray"); }
  public static <E extends Enum<E>> E enumValueOf(String s) { throw new Unsupported("Refaster.enumValueOf"); }
}
