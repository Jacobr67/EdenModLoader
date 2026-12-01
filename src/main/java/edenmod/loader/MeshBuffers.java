package edenmod.loader;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

/**
 * Loader 0.7.2: bigger shared mesh buffer for mod models.
 * The game compiles every static model into one shared vertex buffer and one opaque index buffer, allocated once with
 * fixed sizes in FBXPart's static initialiser (LDC size; INVOKESTATIC (I)FloatBuffer / (I)ShortBuffer; PUTSTATIC
 * vertexB / indicesB). The game's own models fill them almost completely, so mod models ran out of room ("no room left
 * in the game's mesh buffer", models skipped, pieces missing from the build menu). This grows those two sizes by half.
 * The glass and foliage index buffers and everything else stay as they are. Called from Agent$Transformer.transform
 * just before it returns; does nothing for any other class, or if the code does not look exactly as expected.
 */
public final class MeshBuffers {
    static final String FBXPART = "net/osaris/alchemist/descriptors/FBXPart";
    static final double GROW = 1.5;
    private static volatile boolean done;

    private MeshBuffers() {}

    public static byte[] finish(byte[] out, String name, byte[] bytes) {
        try {
            if (out != null || done || !FBXPART.equals(name) || bytes == null || !GameMap.buildAccepted) return out;
            done = true;
            ClassNode cn = new ClassNode();
            new ClassReader(bytes).accept(cn, 0);
            MethodNode clinit = null;
            for (MethodNode m : cn.methods) if (m.name.equals("<clinit>")) clinit = m;
            if (clinit == null) { Log.warn("Mesh buffer: FBXPart has no static initialiser - left as it is"); return null; }
            StringBuilder notes = new StringBuilder();
            int hits = 0;
            for (AbstractInsnNode in : clinit.instructions.toArray()) {
                if (!(in instanceof FieldInsnNode)) continue;
                FieldInsnNode f = (FieldInsnNode) in;
                if (f.getOpcode() != Opcodes.PUTSTATIC || !f.owner.equals(FBXPART) || !(f.name.equals("vertexB") || f.name.equals("indicesB"))) continue;
                AbstractInsnNode call = f.getPrevious(), size = call == null ? null : call.getPrevious();
                if (!(call instanceof MethodInsnNode) || !(size instanceof LdcInsnNode) || !(((LdcInsnNode) size).cst instanceof Integer)) {
                    Log.warn("Mesh buffer: unexpected code before FBXPart." + f.name + " - left as it is"); return null;
                }
                String d = ((MethodInsnNode) call).desc;
                if (!d.equals("(I)Ljava/nio/FloatBuffer;") && !d.equals("(I)Ljava/nio/ShortBuffer;")) {
                    Log.warn("Mesh buffer: unexpected allocator for FBXPart." + f.name + " - left as it is"); return null;
                }
                int old = (Integer) ((LdcInsnNode) size).cst;
                int grown = (int) (old * GROW);
                grown -= grown % (f.name.equals("vertexB") ? 8 : 3);           // whole vertices (8 floats) / triangles
                ((LdcInsnNode) size).cst = grown;
                notes.append(notes.length() == 0 ? "" : ", ").append(f.name).append(' ').append(old).append(" -> ").append(grown);
                hits++;
            }
            if (hits != 2) { Log.warn("Mesh buffer: found " + hits + " of 2 buffer sizes in FBXPart - left as it is"); return null; }
            ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            cn.accept(w);
            Log.info("Bigger mesh buffer for mod models: " + notes);
            String h = Status.hooks;
            Status.hooks = (h == null || h.equals("none yet") ? "" : h + ", ") + "bigger mesh buffer (" + notes + ")@" + FBXPART.replace('/', '.');
            return w.toByteArray();
        } catch (Throwable t) {
            Log.error("Mesh buffer: could not grow it (left as it is)", t);
            return out;
        }
    }
}
