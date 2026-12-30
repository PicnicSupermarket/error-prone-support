package tech.picnic.errorprone.refasterrules;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import java.util.ArrayList;
import org.testng.Assert;
import tech.picnic.errorprone.refaster.test.RefasterRuleCollectionTestCase;

@SuppressWarnings("deprecation" /* Rules target deprecated API. */)
final class TestNGToAssertJRulesTest implements RefasterRuleCollectionTestCase {
  void testFail() {
    Assert.fail();
  }

  void testFailWithString() {
    Assert.fail("foo");
  }

  void testFailWithStringAndThrowable() {
    Assert.fail("foo", new IllegalStateException());
  }

  void testAssertThatIsTrue() {
    Assert.assertTrue(true);
  }

  void testAssertThatWithFailMessageIsTrue() {
    Assert.assertTrue(true, "foo");
  }

  void testAssertThatIsFalse() {
    Assert.assertFalse(true);
  }

  void testAssertThatWithFailMessageIsFalse() {
    Assert.assertFalse(true, "foo");
  }

  void testAssertThatIsNull() {
    Assert.assertNull(new Object());
  }

  void testAssertThatWithFailMessageIsNull() {
    Assert.assertNull(new Object(), "foo");
  }

  void testAssertThatIsNotNull() {
    Assert.assertNotNull(new Object());
  }

  void testAssertThatWithFailMessageIsNotNull() {
    Assert.assertNotNull(new Object(), "foo");
  }

  void testAssertThatIsSameAs() {
    Assert.assertSame(new Object(), new StringBuilder());
  }

  void testAssertThatWithFailMessageIsSameAs() {
    Assert.assertSame(new Object(), new StringBuilder(), "foo");
  }

  void testAssertThatIsNotSameAs() {
    Assert.assertNotSame(new Object(), new StringBuilder());
  }

  void testAssertThatWithFailMessageIsNotSameAs() {
    Assert.assertNotSame(new Object(), new StringBuilder(), "foo");
  }

  void testAssertThatIsEqualTo() {
    Assert.assertEquals(true, false);
    Assert.assertEquals(true, Boolean.FALSE);
    Assert.assertEquals(Boolean.TRUE, false);
    Assert.assertEquals(Boolean.TRUE, Boolean.FALSE);
    Assert.assertEquals((byte) 0, (byte) 1);
    Assert.assertEquals((byte) 0, Byte.decode("1"));
    Assert.assertEquals(Byte.decode("0"), (byte) 1);
    Assert.assertEquals(Byte.decode("0"), Byte.decode("1"));
    Assert.assertEquals('a', 'b');
    Assert.assertEquals('a', Character.valueOf('b'));
    Assert.assertEquals(Character.valueOf('a'), 'b');
    Assert.assertEquals(Character.valueOf('a'), Character.valueOf('b'));
    Assert.assertEquals((short) 0, (short) 1);
    Assert.assertEquals((short) 0, Short.decode("1"));
    Assert.assertEquals(Short.decode("0"), (short) 1);
    Assert.assertEquals(Short.decode("0"), Short.decode("1"));
    Assert.assertEquals(0, 1);
    Assert.assertEquals(0, Integer.valueOf(1));
    Assert.assertEquals(Integer.valueOf(0), 1);
    Assert.assertEquals(Integer.valueOf(0), Integer.valueOf(1));
    Assert.assertEquals(0L, 1L);
    Assert.assertEquals(0L, Long.valueOf(1));
    Assert.assertEquals(Long.valueOf(0), 1L);
    Assert.assertEquals(Long.valueOf(0), Long.valueOf(1));
    Assert.assertEquals(0.0f, 1.0f);
    Assert.assertEquals(0.0f, Float.valueOf(1.0f));
    Assert.assertEquals(Float.valueOf(0.0f), 1.0f);
    Assert.assertEquals(Float.valueOf(0.0f), Float.valueOf(1.0f));
    Assert.assertEquals(0.0, 1.0);
    Assert.assertEquals(0.0, Double.valueOf(1.0));
    Assert.assertEquals(Double.valueOf(0.0), 1.0);
    Assert.assertEquals(Double.valueOf(0.0), Double.valueOf(1.0));
    Assert.assertEquals(new Object(), new StringBuilder());
    Assert.assertEquals("actual", "expected");
    Assert.assertEquals(ImmutableMap.of(), ImmutableMap.of(1, 2));
  }

  void testAssertThatWithFailMessageIsEqualTo() {
    Assert.assertEquals(true, false, "foo");
    Assert.assertEquals(true, Boolean.FALSE, "bar");
    Assert.assertEquals(Boolean.TRUE, false, "baz");
    Assert.assertEquals(Boolean.TRUE, Boolean.FALSE, "qux");
    Assert.assertEquals((byte) 0, (byte) 1, "quux");
    Assert.assertEquals((byte) 0, Byte.decode("1"), "corge");
    Assert.assertEquals(Byte.decode("0"), (byte) 1, "grault");
    Assert.assertEquals(Byte.decode("0"), Byte.decode("1"), "garply");
    Assert.assertEquals('a', 'b', "waldo");
    Assert.assertEquals('a', Character.valueOf('b'), "fred");
    Assert.assertEquals(Character.valueOf('a'), 'b', "plugh");
    Assert.assertEquals(Character.valueOf('a'), Character.valueOf('b'), "xyzzy");
    Assert.assertEquals((short) 0, (short) 1, "thud");
    Assert.assertEquals((short) 0, Short.decode("1"), "foo");
    Assert.assertEquals(Short.decode("0"), (short) 1, "bar");
    Assert.assertEquals(Short.decode("0"), Short.decode("1"), "baz");
    Assert.assertEquals(0, 1, "qux");
    Assert.assertEquals(0, Integer.valueOf(1), "quux");
    Assert.assertEquals(Integer.valueOf(0), 1, "corge");
    Assert.assertEquals(Integer.valueOf(0), Integer.valueOf(1), "grault");
    Assert.assertEquals(0L, 1L, "garply");
    Assert.assertEquals(0L, Long.valueOf(1), "waldo");
    Assert.assertEquals(Long.valueOf(0), 1L, "fred");
    Assert.assertEquals(Long.valueOf(0), Long.valueOf(1), "plugh");
    Assert.assertEquals(0.0f, 1.0f, "xyzzy");
    Assert.assertEquals(0.0f, Float.valueOf(1.0f), "thud");
    Assert.assertEquals(Float.valueOf(0.0f), 1.0f, "foo");
    Assert.assertEquals(Float.valueOf(0.0f), Float.valueOf(1.0f), "bar");
    Assert.assertEquals(0.0, 1.0, "baz");
    Assert.assertEquals(0.0, Double.valueOf(1.0), "qux");
    Assert.assertEquals(Double.valueOf(0.0), 1.0, "quux");
    Assert.assertEquals(Double.valueOf(0.0), Double.valueOf(1.0), "corge");
    Assert.assertEquals(new Object(), new StringBuilder(), "grault");
    Assert.assertEquals("actual", "expected", "garply");
    Assert.assertEquals(ImmutableMap.of(), ImmutableMap.of(1, 2), "waldo");
  }

  void testAssertThatIsCloseToOffsetFloat() {
    Assert.assertEquals(1.0f, 2.0f, 0.0f);
  }

  void testAssertThatWithFailMessageIsCloseToOffsetFloat() {
    Assert.assertEquals(1.0f, 2.0f, 0.0f, "foo");
  }

  void testAssertThatIsCloseToOffsetDouble() {
    Assert.assertEquals(1.0, 2.0, 0.0);
  }

  void testAssertThatWithFailMessageIsCloseToOffsetDouble() {
    Assert.assertEquals(1.0, 2.0, 0.0, "foo");
  }

  void testAssertThatContainsExactly() {
    Assert.assertEquals(new boolean[] {false}, new boolean[] {true});
    Assert.assertEquals(new byte[] {2}, new byte[] {1});
    Assert.assertEquals(new char[] {'b'}, new char[] {'a'});
    Assert.assertEquals(new short[] {2}, new short[] {1});
    Assert.assertEquals(new int[] {2}, new int[] {1});
    Assert.assertEquals(new long[] {2L}, new long[] {1L});
    Assert.assertEquals(new float[] {2.0f}, new float[] {1.0f});
    Assert.assertEquals(new double[] {2.0}, new double[] {1.0});
    Assert.assertEquals(new Object[] {"bar"}, new Object[] {"foo"});
  }

  void testAssertThatWithFailMessageContainsExactly() {
    Assert.assertEquals(new boolean[] {false}, new boolean[] {true}, "foo");
    Assert.assertEquals(new byte[] {2}, new byte[] {1}, "bar");
    Assert.assertEquals(new char[] {'b'}, new char[] {'a'}, "baz");
    Assert.assertEquals(new short[] {2}, new short[] {1}, "qux");
    Assert.assertEquals(new int[] {2}, new int[] {1}, "quux");
    Assert.assertEquals(new long[] {2L}, new long[] {1L}, "corge");
    Assert.assertEquals(new float[] {2.0f}, new float[] {1.0f}, "grault");
    Assert.assertEquals(new double[] {2.0}, new double[] {1.0}, "garply");
    Assert.assertEquals(new Object[] {"bar"}, new Object[] {"foo"}, "waldo");
  }

  void testAssertThatContainsExactlyOffsetFloat() {
    Assert.assertEquals(new float[] {2.0f}, new float[] {1.0f}, 0.0f);
  }

  void testAssertThatWithFailMessageContainsExactlyOffsetFloat() {
    Assert.assertEquals(new float[] {2.0f}, new float[] {1.0f}, 0.0f, "foo");
  }

  void testAssertThatContainsExactlyOffsetDouble() {
    Assert.assertEquals(new double[] {2.0}, new double[] {1.0}, 0.0);
  }

  void testAssertThatWithFailMessageContainsExactlyOffsetDouble() {
    Assert.assertEquals(new double[] {2.0}, new double[] {1.0}, 0.0, "foo");
  }

  void testAssertThatContainsExactlyInAnyOrder() {
    Assert.assertEqualsNoOrder(new Object[] {"bar"}, new Object[] {"foo"});
  }

  void testAssertThatWithFailMessageContainsExactlyInAnyOrder() {
    Assert.assertEqualsNoOrder(new Object[] {"bar"}, new Object[] {"foo"}, "foo");
  }

  void testAssertThatToIterableContainsExactlyElementsOfImmutableListCopyOf() {
    Assert.assertEquals(new ArrayList<Number>().iterator(), new ArrayList<Integer>().iterator());
    Assert.assertEquals(new ArrayList<Number>().iterator(), new ArrayList<String>().iterator());
  }

  void testAssertThatToIterableWithFailMessageContainsExactlyElementsOfImmutableListCopyOf() {
    Assert.assertEquals(
        new ArrayList<Number>().iterator(), new ArrayList<Integer>().iterator(), "foo");
    Assert.assertEquals(
        new ArrayList<Number>().iterator(), new ArrayList<String>().iterator(), "bar");
  }

  void testAssertThatContainsExactlyElementsOf() {
    Assert.assertEquals(
        Iterables.unmodifiableIterable(new ArrayList<Number>()),
        Iterables.unmodifiableIterable(new ArrayList<Integer>()));
    Assert.assertEquals(
        Iterables.unmodifiableIterable(new ArrayList<Number>()),
        Iterables.unmodifiableIterable(new ArrayList<String>()));
    Assert.assertEquals(new ArrayList<Number>(), new ArrayList<Integer>());
    Assert.assertEquals(new ArrayList<Number>(), new ArrayList<String>());
  }

  void testAssertThatWithFailMessageContainsExactlyElementsOf() {
    Assert.assertEquals(
        Iterables.unmodifiableIterable(new ArrayList<Number>()),
        Iterables.unmodifiableIterable(new ArrayList<Integer>()),
        "foo");
    Assert.assertEquals(
        Iterables.unmodifiableIterable(new ArrayList<Number>()),
        Iterables.unmodifiableIterable(new ArrayList<String>()),
        "bar");
    Assert.assertEquals(new ArrayList<Number>(), new ArrayList<Integer>(), "baz");
    Assert.assertEquals(new ArrayList<Number>(), new ArrayList<String>(), "qux");
  }

  void testAssertThatHasSameElementsAs() {
    Assert.assertEquals(ImmutableSet.<Number>of(), ImmutableSet.<Integer>of());
    Assert.assertEquals(ImmutableSet.<Number>of(), ImmutableSet.<String>of());
  }

  void testAssertThatWithFailMessageHasSameElementsAs() {
    Assert.assertEquals(ImmutableSet.<Number>of(), ImmutableSet.<Integer>of(), "foo");
    Assert.assertEquals(ImmutableSet.<Number>of(), ImmutableSet.<String>of(), "bar");
  }

  void testAssertThatIsNotEqualTo() {
    Assert.assertNotEquals(true, false);
    Assert.assertNotEquals((byte) 0, (byte) 1);
    Assert.assertNotEquals('a', 'b');
    Assert.assertNotEquals((short) 0, (short) 1);
    Assert.assertNotEquals(0, 1);
    Assert.assertNotEquals(0L, 1L);
    Assert.assertNotEquals(0.0f, 1.0f);
    Assert.assertNotEquals(0.0, 1.0);
    Assert.assertNotEquals(new Object(), new StringBuilder());
    Assert.assertNotEquals("foo", "bar");
    Assert.assertNotEquals(ImmutableSet.of(), ImmutableSet.of(1));
    Assert.assertNotEquals(ImmutableMap.of(), ImmutableMap.of(1, 2));
  }

  void testAssertThatWithFailMessageIsNotEqualTo() {
    Assert.assertNotEquals(true, false, "foo");
    Assert.assertNotEquals((byte) 0, (byte) 1, "bar");
    Assert.assertNotEquals('a', 'b', "baz");
    Assert.assertNotEquals((short) 0, (short) 1, "qux");
    Assert.assertNotEquals(0, 1, "quux");
    Assert.assertNotEquals(0L, 1L, "corge");
    Assert.assertNotEquals(0.0f, 1.0f, "grault");
    Assert.assertNotEquals(0.0, 1.0, "garply");
    Assert.assertNotEquals(new Object(), new StringBuilder(), "waldo");
    Assert.assertNotEquals("foo", "bar", "fred");
    Assert.assertNotEquals(ImmutableSet.of(), ImmutableSet.of(1), "plugh");
    Assert.assertNotEquals(ImmutableMap.of(), ImmutableMap.of(1, 2), "xyzzy");
  }

  void testAssertThatIsNotCloseToOffsetFloat() {
    Assert.assertNotEquals(1.0f, 2.0f, 0.0f);
  }

  void testAssertThatWithFailMessageIsNotCloseToOffsetFloat() {
    Assert.assertNotEquals(1.0f, 2.0f, 0.0f, "foo");
  }

  void testAssertThatIsNotCloseToOffsetDouble() {
    Assert.assertNotEquals(1.0, 2.0, 0.0);
  }

  void testAssertThatWithFailMessageIsNotCloseToOffsetDouble() {
    Assert.assertNotEquals(1.0, 2.0, 0.0, "foo");
  }

  void testAssertThatThrownBy() {
    Assert.assertThrows((Assert.ThrowingRunnable) null);
    Assert.assertThrows(() -> {});
  }

  void testAssertThatThrownByIsInstanceOf() {
    Assert.assertThrows(IllegalStateException.class, (Assert.ThrowingRunnable) null);
    Assert.assertThrows(IllegalStateException.class, () -> {});
  }
}
