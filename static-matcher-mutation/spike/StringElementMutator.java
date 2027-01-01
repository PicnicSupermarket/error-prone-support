package eps;

import org.pitest.bytecode.ASMVersion;
import org.pitest.mutationtest.engine.gregor.MethodInfo;
import org.pitest.mutationtest.engine.gregor.MethodMutatorFactory;
import org.pitest.mutationtest.engine.gregor.MutationContext;
import org.pitest.reloc.asm.MethodVisitor;
import org.pitest.reloc.asm.Opcodes;

/** Spike: replaces string constants stored directly in an array. */
public final class StringElementMutator implements MethodMutatorFactory {
  @Override
  public String getGloballyUniqueId() {
    return getClass().getName();
  }

  @Override
  public String getName() {
    return "STRING_ELEMENTS";
  }

  @Override
  public MethodVisitor create(MutationContext context, MethodInfo method, MethodVisitor next) {
    return new MethodVisitor(ASMVersion.ASM_VERSION, next) {
      private String constant;

      @Override
      public void visitLdcInsn(Object value) {
        super.visitLdcInsn(value);
        constant = value instanceof String s ? s : null;
      }

      @Override
      public void visitInsn(int op) {
        if (op == Opcodes.AASTORE
            && constant != null
            && context.shouldMutate(
                context.registerMutation(
                    StringElementMutator.this, "replaced array element \"" + constant + "\""))) {
          super.visitInsn(Opcodes.POP);
          super.visitLdcInsn(constant + "$mutated");
        }
        constant = null;
        super.visitInsn(op);
      }

      @Override
      public void visitMethodInsn(int op, String owner, String name, String desc, boolean itf) {
        constant = null;
        super.visitMethodInsn(op, owner, name, desc, itf);
      }
    };
  }
}
