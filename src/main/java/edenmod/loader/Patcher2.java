package edenmod.loader;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Phase-2 hooks: custom models, behaviour use / update / matrix, placement, compartment neighbours, chat and a per-frame tick. Same rules as Patcher. */
final class Patcher2 implements Opcodes {
    static final String HOOKS = Patcher.HOOKS;
    static final String FBXPART = "net/osaris/alchemist/descriptors/FBXPart";
    static final String LOADER_SIG = "(Ljava/lang/String;ILjava/lang/String;Ljava/lang/Object;)V";

    private Patcher2() {}

    static String str(byte[] b) { return new String(b, StandardCharsets.ISO_8859_1); }

    // ---------------------------------------------------------------- models (net.osaris.alchemist.o in be41d0ea)
    static boolean mayBeModelClass(byte[] b) {
        String s = str(b);
        return s.contains("data/objs/compiled/") && s.contains("pack4static") && s.contains("conveyable") && s.contains("buildTotalMesh");
    }

    static byte[] patchModelClass(byte[] bytes, List<String> notes) {
        ClassNode cn = Patcher.read(bytes);
        List<MethodNode> ms = Patcher.methodsWithLdc(cn, "pack4static");
        MethodNode m = null;
        for (MethodNode x : ms) if ((x.access & ACC_STATIC) != 0 && x.desc.equals("(Z)V")) { if (m != null) { notes.add("models: several loader methods"); return null; } m = x; }
        if (m == null) { notes.add("models: loader method (Z)V with 'pack4static' not found"); return null; }
        // LDC "pack4" ; GETSTATIC ? ; INVOKESTATIC self.?(String,int,String,Object)V    (compiled branch)
        MethodInsnNode load = null; int hits = 0;
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (!(n instanceof LdcInsnNode) || !"pack4".equals(((LdcInsnNode) n).cst)) continue;
            AbstractInsnNode a = Patcher.real(n.getNext()), b = a == null ? null : Patcher.real(a.getNext());
            if (a != null && a.getOpcode() == GETSTATIC && b != null && b.getOpcode() == INVOKESTATIC
                    && ((MethodInsnNode) b).owner.equals(cn.name) && ((MethodInsnNode) b).desc.equals(LOADER_SIG)) { load = (MethodInsnNode) b; hits++; }
        }
        if (hits != 1) { notes.add("models: pack4 load call found " + hits + " times"); return null; }
        MethodInsnNode build = null;
        for (AbstractInsnNode n = load.getNext(); n != null; n = n.getNext()) {
            if (n.getOpcode() == INVOKESTATIC && ((MethodInsnNode) n).owner.equals(FBXPART) && ((MethodInsnNode) n).name.equals("buildTotalMesh")) { build = (MethodInsnNode) n; break; }
        }
        if (build == null) { notes.add("models: buildTotalMesh after pack4 not found"); return null; }
        AbstractInsnNode arg = build.getPrevious();
        while (arg != null && arg.getOpcode() < 0) arg = arg.getPrevious();
        if (arg == null || Patcher.intConst(arg) == null) { notes.add("models: unexpected code before buildTotalMesh"); return null; }
        InsnList il = new InsnList();
        il.add(new LdcInsnNode("pack4"));
        il.add(new MethodInsnNode(INVOKESTATIC, HOOKS, "onModelPack", "(Ljava/lang/String;)V", false));
        m.instructions.insertBefore(arg, il);
        GameMap.modelClass = cn.name.replace('/', '.');
        GameMap.hookInstalled("models");
        return Patcher.write(cn);
    }

    // ---------------------------------------------------------------- the game's Elevator behaviour, id 35 (net.osaris.alchemist.e.a.u)
    static final int ELEVATOR_BEHAVIOUR = 35;
    static boolean mayBeBehaviourClass(byte[] b) {
        String s = str(b);
        return s.contains("$nbFloors") && s.contains("$floorHeight");
    }

    static byte[] patchBehaviourClass(byte[] bytes, List<String> notes) {
        ClassNode cn = Patcher.read(bytes);
        String uiCtor = "(L" + cn.name + ";Lnet/osaris/alchemist/e/a;)V";
        MethodNode target = null; int hits = 0;
        for (MethodNode m : cn.methods) {
            if ((m.access & ACC_STATIC) != 0 || !m.desc.equals("(Lnet/osaris/alchemist/e/a;Lnet/osaris/alchemist/c/be;)V")) continue;
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() == INVOKESPECIAL && ((MethodInsnNode) n).name.equals("<init>") && ((MethodInsnNode) n).desc.equals(uiCtor)) {
                    target = m; hits++; break;
                }
            }
        }
        if (hits != 1) { notes.add("behaviour: use method found " + hits + " times"); return null; }
        AbstractInsnNode first = target.instructions.getFirst();
        while (first != null && first.getOpcode() < 0 && !(first instanceof FrameNode)) first = first.getNext();
        if (first instanceof FrameNode) { notes.add("behaviour: method starts with a jump target"); return null; }
        LabelNode cont = new LabelNode();
        InsnList il = new InsnList();
        il.add(new IntInsnNode(BIPUSH, ELEVATOR_BEHAVIOUR));
        il.add(new VarInsnNode(ALOAD, 0));
        il.add(new VarInsnNode(ALOAD, 1));
        il.add(new VarInsnNode(ALOAD, 2));
        il.add(new MethodInsnNode(INVOKESTATIC, HOOKS, "onPieceUse", "(ILjava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Z", false));
        il.add(new JumpInsnNode(IFEQ, cont));
        il.add(new InsnNode(RETURN));
        il.add(cont);
        il.add(new FrameNode(F_SAME, 0, null, 0, null));
        target.instructions.insert(il);
        GameMap.hookInstalled("pieceUse");
        // per-frame update a(part, user, delta): call Hooks.onPieceUpdate(35, this, part) before every return
        MethodNode tick = null; int th = 0;
        for (MethodNode m : cn.methods) {
            if ((m.access & ACC_STATIC) == 0 && m.desc.equals("(Lnet/osaris/alchemist/e/a;Lnet/osaris/alchemist/c/be;F)V")) { tick = m; th++; }
        }
        if (th == 1) {
            for (AbstractInsnNode n = tick.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() != RETURN) continue;
                InsnList t = new InsnList();
                t.add(new IntInsnNode(BIPUSH, ELEVATOR_BEHAVIOUR));
                t.add(new VarInsnNode(ALOAD, 0));
                t.add(new VarInsnNode(ALOAD, 1));
                t.add(new MethodInsnNode(INVOKESTATIC, HOOKS, "onPieceUpdate", "(ILjava/lang/Object;Ljava/lang/Object;)V", false));
                tick.instructions.insertBefore(n, t);
            }
            GameMap.hookInstalled("pieceUpdate");
        } else notes.add("behaviour: update method found " + th + " times (pieceUpdate off)");
        // part matrix a(part, Matrix4) (empty in the game): Hooks.onPieceMatrix(35, this, part, matrix)
        MethodNode mat = null; int mh = 0;
        for (MethodNode m : cn.methods) {
            if ((m.access & ACC_STATIC) == 0 && m.desc.equals("(Lnet/osaris/alchemist/e/a;Lcom/badlogic/gdx/math/Matrix4;)V")) { mat = m; mh++; }
        }
        if (mh == 1) {
            InsnList t = new InsnList();
            t.add(new IntInsnNode(BIPUSH, ELEVATOR_BEHAVIOUR));
            t.add(new VarInsnNode(ALOAD, 0));
            t.add(new VarInsnNode(ALOAD, 1));
            t.add(new VarInsnNode(ALOAD, 2));
            t.add(new MethodInsnNode(INVOKESTATIC, HOOKS, "onPieceMatrix", "(ILjava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V", false));
            mat.instructions.insert(t);
            GameMap.hookInstalled("pieceMatrix");
        } else notes.add("behaviour: part matrix method found " + mh + " times (pieceMatrix off)");
        GameMap.behaviourClass = cn.name.replace('/', '.');
        return Patcher.write(cn);
    }

    // ---------------------------------------------------------------- build placement target (net.osaris.alchemist.l.e())
    static boolean mayBePlacementClass(byte[] b) {
        return str(b).contains("Warning: unsync ids");
    }

    static byte[] patchPlacementClass(byte[] bytes, List<String> notes) {
        ClassNode cn = Patcher.read(bytes);
        MethodNode target = null; int hits = 0;
        for (MethodNode m : cn.methods) {
            if ((m.access & ACC_STATIC) == 0 || !m.desc.equals("()V")) continue;
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof LdcInsnNode && "Warning: unsync ids".equals(((LdcInsnNode) n).cst)) { target = m; hits++; break; }
            }
        }
        if (hits != 1) { notes.add("placement: target method found " + hits + " times"); return null; }
        AbstractInsnNode last = null;
        for (AbstractInsnNode n = target.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == INVOKESTATIC) {
                MethodInsnNode mi = (MethodInsnNode) n;
                if (mi.owner.equals(cn.name) && mi.desc.equals("()V")) last = n;
            }
        }
        AbstractInsnNode after = last == null ? null : last.getNext();
        while (after != null && after.getOpcode() < 0) after = after.getNext();
        if (after == null || after.getOpcode() != RETURN) { notes.add("placement: final call not found"); return null; }
        target.instructions.insertBefore(last, new MethodInsnNode(INVOKESTATIC, HOOKS, "onPlacementTarget", "()V", false));
        GameMap.placementClass = cn.name.replace('/', '.');
        GameMap.hookInstalled("placement");
        patchCamera(cn, notes);
        return Patcher.write(cn);
    }

    // ---------------------------------------------------------------- main camera (loader 0.8.0; same class as the placement target)
    static final String PCAM = "com/badlogic/gdx/graphics/PerspectiveCamera";

    /**
     * The game's camera method (net.osaris.alchemist.l.b(float) in be41d0ea) ends with
     *   GETSTATIC this.e : PerspectiveCamera ; ICONST_1 ; INVOKEVIRTUAL PerspectiveCamera.update(Z)V ; RETURN
     * That sequence must exist exactly once in the class. Hooks.onCamera(camera) is called right before it.
     * A miss only switches this hook off.
     */
    static void patchCamera(ClassNode cn, List<String> notes) {
        MethodNode hit = null; FieldInsnNode load = null; int hits = 0;
        for (MethodNode m : cn.methods) {
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() != INVOKEVIRTUAL) continue;
                MethodInsnNode mi = (MethodInsnNode) n;
                if (!mi.owner.equals(PCAM) || !mi.name.equals("update") || !mi.desc.equals("(Z)V")) continue;
                AbstractInsnNode after = Patcher.real(n.getNext());
                if (after == null || after.getOpcode() != RETURN) continue;
                AbstractInsnNode one = n.getPrevious(); while (one != null && one.getOpcode() < 0) one = one.getPrevious();
                AbstractInsnNode get = one == null ? null : one.getPrevious(); while (get != null && get.getOpcode() < 0) get = get.getPrevious();
                if (one == null || one.getOpcode() != ICONST_1 || get == null || get.getOpcode() != GETSTATIC) continue;
                FieldInsnNode f = (FieldInsnNode) get;
                if (!f.owner.equals(cn.name) || !f.desc.equals("L" + PCAM + ";")) continue;
                hit = m; load = f; hits++;
            }
        }
        if (hits != 1) { notes.add("camera: final camera update found " + hits + " times (camera hook off)"); return; }
        InsnList il = new InsnList();
        il.add(new FieldInsnNode(GETSTATIC, load.owner, load.name, load.desc));
        il.add(new MethodInsnNode(INVOKESTATIC, HOOKS, "onCamera", "(Ljava/lang/Object;)V", false));
        hit.instructions.insertBefore(load, il);
        GameMap.hookInstalled("camera");
    }

    // ---------------------------------------------------------------- compartment neighbours (net.osaris.alchemist.b.i, exact build only)
    static final String COMPARTMENT = "net/osaris/alchemist/b/i";
    static final String NEIGHBOUR_DESC = "(Lnet/osaris/alchemist/world/ae;Lnet/osaris/alchemist/b/i;Lnet/osaris/alchemist/b/i;)V";

    /** public void a(ae, i, i): looks up the compartments on all 10 sides. Hook before its return. */
    static byte[] patchCompartmentClass(byte[] bytes, List<String> notes) {
        ClassNode cn = Patcher.read(bytes);
        MethodNode target = null;
        for (MethodNode m : cn.methods) {
            if (m.name.equals("a") && m.desc.equals(NEIGHBOUR_DESC) && (m.access & ACC_STATIC) == 0) { target = m; break; }
        }
        if (target == null) { notes.add("compartment: neighbour method not found"); return null; }
        int returns = 0;
        for (AbstractInsnNode n = target.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() != RETURN) continue;
            InsnList il = new InsnList();
            il.add(new VarInsnNode(ALOAD, 0));
            il.add(new MethodInsnNode(INVOKESTATIC, HOOKS, "onCompartmentNeighbours", "(Ljava/lang/Object;)V", false));
            target.instructions.insertBefore(n, il);
            returns++;
        }
        if (returns != 1) { notes.add("compartment: " + returns + " returns"); return null; }
        GameMap.compartmentClass = cn.name.replace('/', '.');
        GameMap.hookInstalled("compartmentNeighbours");
        return Patcher.write(cn);
    }

    // ---------------------------------------------------------------- chat commands (net.osaris.alchemist.i.g.b(String)Z)
    static boolean mayBeChatClass(byte[] b) {
        String s = str(b);
        return s.contains("exporttexts") && s.contains("exportruin") && s.contains("publish");
    }

    static byte[] patchChatClass(byte[] bytes, List<String> notes) {
        ClassNode cn = Patcher.read(bytes);
        MethodNode target = null; int hits = 0;
        for (MethodNode m : Patcher.methodsWithLdc(cn, "exporttexts")) {
            if ((m.access & ACC_STATIC) != 0 && m.desc.equals("(Ljava/lang/String;)Z")) { target = m; hits++; }
        }
        if (hits != 1) { notes.add("chat: command method found " + hits + " times"); return null; }
        AbstractInsnNode first = target.instructions.getFirst();
        while (first != null && first.getOpcode() < 0 && !(first instanceof FrameNode)) first = first.getNext();
        if (first instanceof FrameNode) { notes.add("chat: method starts with a jump target"); return null; }
        LabelNode cont = new LabelNode();
        InsnList il = new InsnList();
        il.add(new VarInsnNode(ALOAD, 0));
        il.add(new MethodInsnNode(INVOKESTATIC, HOOKS, "onChatCommand", "(Ljava/lang/String;)Z", false));
        il.add(new JumpInsnNode(IFEQ, cont));
        il.add(new InsnNode(ICONST_1));
        il.add(new InsnNode(IRETURN));
        il.add(cont);
        il.add(new FrameNode(F_SAME, 0, null, 0, null));
        target.instructions.insert(il);
        GameMap.hookInstalled("chat");
        return Patcher.write(cn);
    }

    // ---------------------------------------------------------------- per-frame tick: ApplicationListener.render()
    static boolean mayBeAppClass(byte[] b) {
        String s = str(b);
        return (s.contains("com/badlogic/gdx/ApplicationListener") || s.contains("com/badlogic/gdx/Game")) && s.contains("render");
    }

    static byte[] patchAppClass(byte[] bytes, List<String> notes) {
        ClassNode cn = Patcher.read(bytes);
        boolean app = "com/badlogic/gdx/Game".equals(cn.superName) || (cn.interfaces != null && cn.interfaces.contains("com/badlogic/gdx/ApplicationListener"));
        if (!app || !cn.name.startsWith("net/osaris/alchemist/")) { notes.add("frame: not the ApplicationListener"); return null; }
        MethodNode r = Patcher.method(cn, "render", "()V");
        if (r == null || r.instructions.size() == 0) { notes.add("frame: render() not found"); return null; }
        // frame end (loader 0.8.0): before every return of render(), after the screen and its HUD are drawn
        int ends = 0;
        for (AbstractInsnNode n = r.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() != RETURN) continue;
            r.instructions.insertBefore(n, new MethodInsnNode(INVOKESTATIC, HOOKS, "onFrameEnd", "()V", false));
            ends++;
        }
        r.instructions.insert(new MethodInsnNode(INVOKESTATIC, HOOKS, "onFrame", "()V", false));
        GameMap.appClass = cn.name.replace('/', '.');
        GameMap.hookInstalled("frame");
        if (ends > 0) GameMap.hookInstalled("frameEnd"); else notes.add("frameEnd: render() has no return");
        return Patcher.write(cn);
    }

    // ---------------------------------------------------------------- land vehicle driving step (net.osaris.alchemist.c.eb, exact build only, loader 0.9.0)
    static final String VEHICLE = "net/osaris/alchemist/c/eb";

    /** e(float dt, boolean): the drive / engine-sound step of every land vehicle, run before the vehicle moves.
     *  Hook before every return: Hooks.onVehicleUpdate(this, dt). */
    static byte[] patchVehicleClass(byte[] bytes, List<String> notes) {
        ClassNode cn = Patcher.read(bytes);
        boolean speed = false, bank = false;
        for (org.objectweb.asm.tree.FieldNode f : cn.fields) {
            if (f.name.equals("cM") && f.desc.equals("F")) speed = true;
            if (f.name.equals("cT") && f.desc.equals("I")) bank = true;
        }
        if (!speed || !bank) { notes.add("vehicle: tuning fields not found"); return null; }
        MethodNode target = null; int hits = 0;
        for (MethodNode m : cn.methods) {
            if ((m.access & ACC_STATIC) == 0 && m.name.equals("e") && m.desc.equals("(FZ)V")) { target = m; hits++; }
        }
        if (hits != 1) { notes.add("vehicle: drive step found " + hits + " times"); return null; }
        int returns = 0;
        for (AbstractInsnNode n = target.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() != RETURN) continue;
            InsnList il = new InsnList();
            il.add(new VarInsnNode(ALOAD, 0));
            il.add(new VarInsnNode(FLOAD, 1));
            il.add(new MethodInsnNode(INVOKESTATIC, HOOKS, "onVehicleUpdate", "(Ljava/lang/Object;F)V", false));
            target.instructions.insertBefore(n, il);
            returns++;
        }
        if (returns == 0) { notes.add("vehicle: drive step has no return"); return null; }
        GameMap.vehicleClass = cn.name.replace('/', '.');
        GameMap.hookInstalled("vehicle");
        return Patcher.write(cn);
    }

    @SuppressWarnings("unused") private static List<String> none() { return new ArrayList<>(); }

    // ---------------------------------------------------------------- G-buffer pass (loader 0.9.5; the in-game screen, net.osaris.alchemist.u in be41d0ea and 4d5b6abb)
    static final String DFB = "com/badlogic/gdx/graphics/glutils/DeferredFrameBuffer";

    static boolean mayBeScreenClass(byte[] b) {
        String s = str(b);
        return s.contains(DFB) && s.contains("com/badlogic/gdx/Screen");
    }

    /**
     * In the screen's render method the world is drawn as
     *   GETSTATIC X.r : DeferredFrameBuffer ; INVOKEVIRTUAL begin()V ... geometry ... GETSTATIC X.r ; INVOKEVIRTUAL end()V
     * Exactly one method of the class must call both begin()V and end()V on a DeferredFrameBuffer, and end() exactly once,
     * on a GETSTATIC of the same static field as begin(). Hooks.onGBufferPass() goes right before that GETSTATIC
     * (empty operand stack there). A miss only switches this hook off; "not the screen" lets the agent keep looking.
     */
    static byte[] patchScreenClass(byte[] bytes, List<String> notes) {
        ClassNode cn = Patcher.read(bytes);
        boolean screen = cn.interfaces != null && cn.interfaces.contains("com/badlogic/gdx/Screen");
        if (!screen || !cn.name.startsWith("net/osaris/alchemist/")) { notes.add("gbuffer: not the screen class"); return null; }
        MethodNode hit = null; FieldInsnNode recv = null; int methods = 0;
        for (MethodNode m : cn.methods) {
            FieldInsnNode beginRecv = null, endRecv = null; int begins = 0, ends = 0;
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() != INVOKEVIRTUAL) continue;
                MethodInsnNode mi = (MethodInsnNode) n;
                if (!mi.owner.equals(DFB) || !mi.desc.equals("()V")) continue;
                AbstractInsnNode p = n.getPrevious(); while (p != null && p.getOpcode() < 0) p = p.getPrevious();
                FieldInsnNode f = p != null && p.getOpcode() == GETSTATIC ? (FieldInsnNode) p : null;
                if (mi.name.equals("begin")) { begins++; beginRecv = f; }
                else if (mi.name.equals("end")) { ends++; endRecv = f; }
            }
            if (begins == 0 && ends == 0) continue;
            methods++;
            if (begins == 1 && ends == 1 && beginRecv != null && endRecv != null && beginRecv.owner.equals(endRecv.owner)
                    && beginRecv.name.equals(endRecv.name) && endRecv.desc.equals("L" + DFB + ";")) { hit = m; recv = endRecv; }
        }
        if (methods == 0) { notes.add("gbuffer: not the screen class (no G-buffer use)"); return null; }
        if (methods != 1 || hit == null) { notes.add("gbuffer: G-buffer begin/end pattern found in " + methods + " methods, unique match " + (hit != null)); return null; }
        hit.instructions.insertBefore(recv, new MethodInsnNode(INVOKESTATIC, HOOKS, "onGBufferPass", "()V", false));
        GameMap.screenClass = cn.name.replace('/', '.');
        GameMap.hookInstalled("gbufferPass");
        return Patcher.write(cn);
    }
}
