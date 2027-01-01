package eps;

import org.pitest.bytecode.ASMVersion;
import org.pitest.mutationtest.engine.gregor.MethodInfo;
import org.pitest.mutationtest.engine.gregor.MethodMutatorFactory;
import org.pitest.mutationtest.engine.gregor.MutationContext;
import org.pitest.reloc.asm.MethodVisitor;
import org.pitest.reloc.asm.Opcodes;
import org.pitest.reloc.asm.Type;

/** Mutates the construction of Error Prone matchers. */
public abstract class MatcherMutator implements MethodMutatorFactory {
  private static final String MATCHERS = "com/google/errorprone/matchers/";

  @Override
  public String getGloballyUniqueId() {
    return getClass().getName();
  }

  @Override
  public String getName() {
    return "ERROR_PRONE_MATCHERS";
  }

  private static boolean isMatcher(Type type) {
    return type.getSort() == Type.OBJECT && type.getInternalName().startsWith(MATCHERS);
  }

  /**
   * Drops calls such as {@code .named("foo")} and {@code .withParameters("int")} from a method
   * matcher. Type constraints are left alone: tests rarely cover unrelated types, and the wildcards
   * {@code anyClass()} and {@code withAnyName()} constrain nothing.
   */
  public static final class DropConstraint extends MatcherMutator {
    @Override
    public MethodVisitor create(MutationContext context, MethodInfo method, MethodVisitor next) {
      return new MethodVisitor(ASMVersion.ASM_VERSION, next) {
        @Override
        public void visitMethodInsn(int op, String owner, String name, String desc, boolean itf) {
          if (op == Opcodes.INVOKEINTERFACE
              && owner.startsWith(MATCHERS)
              && (name.startsWith("named") || name.startsWith("with"))
              && !name.equals("withAnyName")
              && isMatcher(Type.getReturnType(desc))
              && context.shouldMutate(
                  context.registerMutation(DropConstraint.this, "dropped ." + name + "(...)"))) {
            for (Type ignored : Type.getArgumentTypes(desc)) {
              super.visitInsn(Opcodes.POP);
            }
          } else {
            super.visitMethodInsn(op, owner, name, desc, itf);
          }
        }
      };
    }
  }

  /** Replaces an operand of {@code allOf} or {@code anyOf}. */
  private abstract static class ReplaceOperand extends MatcherMutator {
    abstract String replacement();

    @Override
    public MethodVisitor create(MutationContext context, MethodInfo method, MethodVisitor next) {
      return new MethodVisitor(ASMVersion.ASM_VERSION, next) {
        private boolean matcherOnStack;

        @Override
        public void visitMethodInsn(int op, String owner, String name, String desc, boolean itf) {
          super.visitMethodInsn(op, owner, name, desc, itf);
          matcherOnStack = isMatcher(Type.getReturnType(desc));
        }

        @Override
        public void visitFieldInsn(int op, String owner, String name, String desc) {
          super.visitFieldInsn(op, owner, name, desc);
          matcherOnStack = isMatcher(Type.getType(desc));
        }

        @Override
        public void visitInvokeDynamicInsn(
            String name, String desc, org.pitest.reloc.asm.Handle handle, Object... args) {
          super.visitInvokeDynamicInsn(name, desc, handle, args);
          matcherOnStack = isMatcher(Type.getReturnType(desc));
        }

        @Override
        public void visitInsn(int op) {
          if (op == Opcodes.AASTORE
              && matcherOnStack
              && context.shouldMutate(
                  context.registerMutation(
                      ReplaceOperand.this, "replaced operand with " + replacement() + "()"))) {
            super.visitInsn(Opcodes.POP);
            super.visitMethodInsn(
                Opcodes.INVOKESTATIC,
                MATCHERS + "Matchers",
                replacement(),
                "()L" + MATCHERS + "Matcher;",
                false);
          }
          matcherOnStack = false;
          super.visitInsn(op);
        }
      };
    }
  }

  public static final class Anything extends ReplaceOperand {
    @Override
    String replacement() {
      return "anything";
    }
  }

  public static final class Nothing extends ReplaceOperand {
    @Override
    String replacement() {
      return "nothing";
    }
  }
}
