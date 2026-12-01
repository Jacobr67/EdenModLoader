package edenmod.loader;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Finds the hook points by fixed strings and method shapes (never by obfuscated names) and injects one static
 * call into each. If anything is missing or ambiguous the class is left untouched (returns null).
 */
public final class Patcher implements Opcodes {
    public static final String ANCHOR_MENU = "Building parts";
    public static final String ANCHOR_CONTENT = "json/structures";
    public static final String ANCHOR_DESCRIPTORS = "json/events/descriptors";
    static final String HOOKS = "edenmod/api/Hooks";
    static final String COST = "net/osaris/alchemist/descriptors/Cost";
    static final String EVENT_DESCRIPTOR = "net/osaris/alchemist/descriptors/EventDescriptor";

    private Patcher() {}

    public static boolean mayBeElementClass(byte[] b) {
        String s = new String(b, StandardCharsets.ISO_8859_1);
        return s.contains(ANCHOR_MENU) && s.contains("(Ljava/util/ArrayList;ZZ)V");
    }

    public static boolean mayBeRegistryClass(byte[] b) {
        String s = new String(b, StandardCharsets.ISO_8859_1);
        return s.contains(ANCHOR_CONTENT) && s.contains(ANCHOR_DESCRIPTORS);
    }

    // ------------------------------------------------------------------ build menu / element class
    public static byte[] patchElementClass(byte[] bytes, List<String> notes) {
        ClassNode cn = read(bytes);
        String self = cn.name;
        String selfDesc = "L" + self + ";";

        List<MethodNode> anchored = methodsWithLdc(cn, ANCHOR_MENU);
        if (anchored.size() != 1) { notes.add("menu: anchor '" + ANCHOR_MENU + "' found in " + anchored.size() + " methods of " + self); return null; }
        MethodNode menu = anchored.get(0);
        if ((menu.access & ACC_STATIC) == 0 || !menu.desc.equals("()V")) { notes.add("menu: anchored method has unexpected shape " + menu.desc); return null; }

        // pattern: GETSTATIC self.X ArrayList ; ICONST_1 ; ICONST_0 ; INVOKESTATIC self.Y (ArrayList;ZZ)V
        FieldInsnNode listGet = null;
        int hits = 0;
        for (AbstractInsnNode n = menu.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() != GETSTATIC) continue;
            FieldInsnNode f = (FieldInsnNode) n;
            if (!f.owner.equals(self) || !f.desc.equals("Ljava/util/ArrayList;")) continue;
            AbstractInsnNode a = real(f.getNext()), b = real(a == null ? null : a.getNext()), c = real(b == null ? null : b.getNext());
            if (a != null && a.getOpcode() == ICONST_1 && b != null && b.getOpcode() == ICONST_0 && c != null && c.getOpcode() == INVOKESTATIC) {
                MethodInsnNode m = (MethodInsnNode) c;
                if (m.owner.equals(self) && m.desc.equals("(Ljava/util/ArrayList;ZZ)V")) { listGet = f; hits++; }
            }
        }
        if (hits != 1) { notes.add("menu: finish-call pattern found " + hits + " times (need exactly 1)"); return null; }

        // element lookup: static (I)Lself; containing 1024 and 6144, which calls another static (I)Lself;
        String lookup = null, lookupCallee = null; int lookups = 0;
        for (MethodNode m : cn.methods) {
            if ((m.access & ACC_STATIC) == 0 || !m.desc.equals("(I)" + selfDesc)) continue;
            boolean k1024 = false, k6144 = false; String callee = null;
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                Integer v = intConst(n);
                if (v != null && v == 1024) k1024 = true;
                if (v != null && v == 6144) k6144 = true;
                if (n.getOpcode() == INVOKESTATIC) { MethodInsnNode mi = (MethodInsnNode) n; if (mi.owner.equals(self) && mi.desc.equals("(I)" + selfDesc)) callee = mi.name; }
            }
            if (k1024 && k6144 && callee != null) { lookup = m.name; lookupCallee = callee; lookups++; }
        }
        if (lookups != 1) { notes.add("menu: element lookup method found " + lookups + " times"); return null; }
        String idGet = null, idMapOwner = null;
        MethodNode callee = method(cn, lookupCallee, "(I)" + selfDesc);
        if (callee != null) for (AbstractInsnNode n = callee.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == INVOKEVIRTUAL) { MethodInsnNode mi = (MethodInsnNode) n; if (mi.desc.equals("(I)Ljava/lang/Object;")) { idGet = mi.name; idMapOwner = mi.owner; } }
        }
        if (idGet == null) { notes.add("menu: id-map get method not found"); return null; }

        // name/description setter (String,String)Lself;
        List<String[]> nd = new ArrayList<>();
        for (MethodNode m : cn.methods) {
            if ((m.access & ACC_STATIC) != 0 || !m.desc.equals("(Ljava/lang/String;Ljava/lang/String;)" + selfDesc)) continue;
            List<String> puts = putFields(m, self, "Ljava/lang/String;");
            if (puts.size() == 2) nd.add(new String[]{puts.get(0), puts.get(1)});
        }
        if (nd.size() != 1) { notes.add("menu: name/description setter found " + nd.size() + " times"); return null; }

        // cost setter (Cost)Lself; that also writes EventDescriptor.cost
        String costField = null, descriptorField = null; int costHits = 0;
        for (MethodNode m : cn.methods) {
            if ((m.access & ACC_STATIC) != 0 || !m.desc.equals("(L" + COST + ";)" + selfDesc)) continue;
            List<String> puts = putFields(m, self, "L" + COST + ";");
            boolean writesDescriptorCost = false; String dfield = null;
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() == PUTFIELD) { FieldInsnNode f = (FieldInsnNode) n; if (f.owner.equals(EVENT_DESCRIPTOR) && f.name.equals("cost")) writesDescriptorCost = true; }
                if (n.getOpcode() == GETFIELD) { FieldInsnNode f = (FieldInsnNode) n; if (f.owner.equals(self) && f.desc.equals("L" + EVENT_DESCRIPTOR + ";")) dfield = f.name; }
            }
            if (puts.size() == 1 && writesDescriptorCost && dfield != null) { costField = puts.get(0); descriptorField = dfield; costHits++; }
        }
        if (costHits != 1) { notes.add("menu: cost setter found " + costHits + " times"); return null; }

        // unlock setter (Lm;Z)Lself; : PUTFIELD obj + PUTFIELD boolean from param 2
        String unlockField = null, unlockFlag = null, mDesc = null; int unlockHits = 0;
        for (MethodNode m : cn.methods) {
            if ((m.access & ACC_STATIC) != 0 || !m.desc.endsWith(";Z)" + selfDesc) || !m.desc.startsWith("(Lnet/osaris/alchemist/")) continue;
            String pdesc = m.desc.substring(1, m.desc.indexOf(";Z)") + 1);
            List<FieldInsnNode> puts = allPutFields(m, self);
            if (puts.size() != 2) continue;
            if (puts.get(0).desc.equals(pdesc) && puts.get(1).desc.equals("Z")) {
                unlockField = puts.get(0).name; unlockFlag = puts.get(1).name; mDesc = pdesc; unlockHits++;
            }
        }
        if (unlockHits != 1) { notes.add("menu: unlock setter found " + unlockHits + " times"); return null; }
        String milestone = null; int msHits = 0;
        for (MethodNode m : cn.methods) {
            if ((m.access & ACC_STATIC) != 0 || !m.desc.equals("(" + mDesc + ")" + selfDesc)) continue;
            List<FieldInsnNode> puts = allPutFields(m, self);
            if (puts.size() == 1 && puts.get(0).desc.equals(mDesc) && !puts.get(0).name.equals(unlockField)) { milestone = puts.get(0).name; msHits++; }
        }
        if (msHits != 1) { notes.add("menu: milestone setter found " + msHits + " times"); return null; }

        // header constructor (String, boolean): writes the kind (int) field and the name field
        MethodNode hdr = method(cn, "<init>", "(Ljava/lang/String;Z)V");
        if (hdr == null) { notes.add("menu: header constructor (String,boolean) not found"); return null; }
        // field initializers are inlined into constructors, so look for the int field set to "flag ? 12 : 11"
        List<String> ints = new ArrayList<>();
        for (AbstractInsnNode n = hdr.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() != PUTFIELD) continue;
            FieldInsnNode f = (FieldInsnNode) n;
            if (!f.owner.equals(self) || !f.desc.equals("I")) continue;
            AbstractInsnNode p = n.getPrevious();
            while (p != null && p.getOpcode() < 0) p = p.getPrevious();
            Integer v = p == null ? null : intConst(p);
            if (v == null || v != 11) continue;
            boolean has12 = false;
            for (AbstractInsnNode q = p.getPrevious(); q != null && q != hdr.instructions.getFirst(); q = q.getPrevious()) {
                if (q.getOpcode() == PUTFIELD) break;
                Integer w = intConst(q);
                if (w != null && w == 12) { has12 = true; break; }
            }
            if (has12) ints.add(f.name);
        }
        List<String> strs = putFields(hdr, self, "Ljava/lang/String;");
        if (ints.size() != 1 || !strs.contains(nd.get(0)[0])) { notes.add("menu: header constructor has unexpected shape (kind fields " + ints + ")"); return null; }

        // inject: Hooks.onBuildMenu(<menu list>) right before the finishing call
        InsnList inj = new InsnList();
        inj.add(new FieldInsnNode(GETSTATIC, self, listGet.name, listGet.desc));
        inj.add(new MethodInsnNode(INVOKESTATIC, HOOKS, "onBuildMenu", "(Ljava/util/ArrayList;)V", false));
        menu.instructions.insertBefore(listGet, inj);

        GameMap.elementClass = self.replace('/', '.');
        GameMap.menuListField = listGet.name;
        GameMap.lookupMethod = lookup;
        GameMap.nameField = nd.get(0)[0];
        GameMap.descField = nd.get(0)[1];
        GameMap.kindField = ints.get(0);
        GameMap.descriptorField = descriptorField;
        GameMap.costField = costField;
        GameMap.unlockField = unlockField;
        GameMap.unlockFlagField = unlockFlag;
        GameMap.milestoneField = milestone;
        GameMap.idMapGetMethod = idGet;
        GameMap.idMapClass = idMapOwner.replace('/', '.');
        // optional: preview zoom field (GETFIELD self.X:F; FMUL; LDC 0.17f in the preview renderer)
        java.util.Set<String> zooms = new java.util.HashSet<>();
        for (MethodNode mm : cn.methods) {
            for (AbstractInsnNode n = mm.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() != GETFIELD) continue;
                FieldInsnNode f = (FieldInsnNode) n;
                if (!f.owner.equals(self) || !f.desc.equals("F")) continue;
                AbstractInsnNode a = next(n), b = a == null ? null : next(a);
                if (a != null && a.getOpcode() == FMUL && b instanceof LdcInsnNode && Float.valueOf(0.17f).equals(((LdcInsnNode) b).cst)) zooms.add(f.name);
            }
        }
        GameMap.zoomField = zooms.size() == 1 ? zooms.iterator().next() : null;
        if (GameMap.zoomField == null) notes.add("menu: preview zoom field not found (" + zooms + "), previewScale ignored");
        GameMap.menuReady = true; GameMap.hookInstalled("buildMenu");
        notes.add("menu: hook injected into " + self + "." + menu.name + menu.desc + " before " + listGet.name + " finish call");
        return write(cn);
    }

    // ------------------------------------------------------------------ descriptor registry class
    public static byte[] patchRegistryClass(byte[] bytes, List<String> notes) {
        ClassNode cn = read(bytes);
        String self = cn.name;
        List<MethodNode> anchored = methodsWithLdc(cn, ANCHOR_CONTENT);
        if (anchored.size() != 1) { notes.add("content: anchor '" + ANCHOR_CONTENT + "' found in " + anchored.size() + " methods of " + self); return null; }
        MethodNode m = anchored.get(0);
        if ((m.access & ACC_STATIC) == 0 || !m.desc.equals("(ZLjava/lang/String;Z)V")) { notes.add("content: anchored method has unexpected shape " + m.desc); return null; }

        String descField = null; boolean afterLdc = false; int ldcCount = 0;
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof LdcInsnNode && ANCHOR_DESCRIPTORS.equals(((LdcInsnNode) n).cst)) { afterLdc = true; ldcCount++; }
            if (afterLdc && n.getOpcode() == PUTSTATIC) {
                FieldInsnNode f = (FieldInsnNode) n;
                if (f.owner.equals(self) && f.desc.equals("L" + self + ";")) { descField = f.name; afterLdc = false; }
            }
        }
        if (ldcCount != 1 || descField == null) { notes.add("content: descriptor registry field not found (ldc=" + ldcCount + ")"); return null; }

        String byName = null; int ht = 0; List<String> objFields = new ArrayList<>();
        for (FieldNode f : cn.fields) {
            if ((f.access & ACC_STATIC) != 0) continue;
            if (f.desc.equals("Ljava/util/Hashtable;")) { byName = f.name; ht++; }
            else if (f.desc.startsWith("Lnet/osaris/alchemist/")) objFields.add(f.name + ":" + f.desc);
        }
        if (ht != 1 || objFields.isEmpty()) { notes.add("content: registry fields not found (hashtables=" + ht + ")"); return null; }

        int returns = 0;
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == RETURN) {
                m.instructions.insertBefore(n, new MethodInsnNode(INVOKESTATIC, HOOKS, "onDescriptorsLoaded", "()V", false));
                returns++;
            }
        }
        if (returns == 0) { notes.add("content: no RETURN found"); return null; }

        // registry get(int): GETFIELD self.<idmap>; ILOAD; INVOKEVIRTUAL <idmap>.<get>(I)Object
        String qOwner = null, qGet = null; int getHits = 0;
        for (MethodNode mm : cn.methods) {
            if ((mm.access & ACC_STATIC) != 0 || !mm.desc.equals("(I)Ljava/lang/Object;")) continue;
            for (AbstractInsnNode n = mm.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) n).desc.equals("(I)Ljava/lang/Object;")
                        && objFields.contains(prevField(n) + ":L" + ((MethodInsnNode) n).owner + ";")) {
                    qOwner = ((MethodInsnNode) n).owner; qGet = ((MethodInsnNode) n).name; getHits++;
                }
            }
        }
        if (getHits != 1) { notes.add("content: registry get(int) found " + getHits + " times"); return null; }
        if (GameMap.idMapClass != null && !GameMap.idMapClass.equals(qOwner.replace('/', '.'))) { notes.add("content: id map class mismatch"); return null; }
        GameMap.idMapClass = qOwner.replace('/', '.');
        GameMap.idMapGetMethod = qGet;
        GameMap.registryClass = self.replace('/', '.');
        GameMap.registryDescriptorsField = descField;
        GameMap.registryByNameField = byName;
        GameMap.registryIdMapFields = objFields.toArray(new String[0]);
        GameMap.contentReady = true; GameMap.hookInstalled("descriptors");
        notes.add("content: hook injected into " + self + "." + m.name + m.desc + " at " + returns + " return(s)");
        return write(cn);
    }

    // ------------------------------------------------------------------ helpers
    private static AbstractInsnNode next(AbstractInsnNode n) {
        AbstractInsnNode x = n.getNext();
        while (x != null && x.getOpcode() < 0) x = x.getNext();
        return x;
    }

    private static String prevField(AbstractInsnNode n) {
        for (AbstractInsnNode p = n.getPrevious(); p != null; p = p.getPrevious()) {
            if (p.getOpcode() == GETFIELD) return ((FieldInsnNode) p).name;
            if (p.getOpcode() == INVOKEVIRTUAL || p.getOpcode() == INVOKESTATIC) return null;
        }
        return null;
    }
    static ClassNode read(byte[] b) {
        ClassNode cn = new ClassNode();
        new ClassReader(b).accept(cn, 0);
        return cn;
    }

    static byte[] write(ClassNode cn) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS); // keep the original stack map frames
        cn.accept(cw);
        return cw.toByteArray();
    }

    static AbstractInsnNode real(AbstractInsnNode n) {
        while (n != null && n.getOpcode() < 0) n = n.getNext();
        return n;
    }

    static Integer intConst(AbstractInsnNode n) {
        int op = n.getOpcode();
        if (op == SIPUSH || op == BIPUSH) return ((IntInsnNode) n).operand;
        if (op >= ICONST_M1 && op <= ICONST_5) return op - ICONST_0;
        if (n instanceof LdcInsnNode && ((LdcInsnNode) n).cst instanceof Integer) return (Integer) ((LdcInsnNode) n).cst;
        return null;
    }

    static List<MethodNode> methodsWithLdc(ClassNode cn, String text) {
        List<MethodNode> out = new ArrayList<>();
        for (MethodNode m : cn.methods) {
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof LdcInsnNode && text.equals(((LdcInsnNode) n).cst)) { out.add(m); break; }
            }
        }
        return out;
    }

    static MethodNode method(ClassNode cn, String name, String desc) {
        for (MethodNode m : cn.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    static List<String> putFields(MethodNode m, String owner, String desc) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == PUTFIELD) { FieldInsnNode f = (FieldInsnNode) n; if (f.owner.equals(owner) && f.desc.equals(desc)) out.add(f.name); }
        }
        return out;
    }

    static List<FieldInsnNode> allPutFields(MethodNode m, String owner) {
        List<FieldInsnNode> out = new ArrayList<>();
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == PUTFIELD) { FieldInsnNode f = (FieldInsnNode) n; if (f.owner.equals(owner)) out.add(f); }
        }
        return out;
    }

    @SuppressWarnings("unused")
    private static InsnNode unused() { return null; }
}
