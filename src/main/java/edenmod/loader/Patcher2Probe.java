package edenmod.loader;

import java.util.List;

/** Offline-check access to the package-private G-buffer patch (used by edenmod.tools.OfflineCheck only). */
public final class Patcher2Probe {
    private Patcher2Probe() {}
    public static boolean screen(byte[] b) { return Patcher2.mayBeScreenClass(b); }
    public static byte[] patchScreen(byte[] b, List<String> notes) { return Patcher2.patchScreenClass(b, notes); }
    /** names of the agent branches checked BEFORE the screen branch that would also claim this class (should be none) */
    public static String earlier(byte[] b) {
        StringBuilder sb = new StringBuilder();
        if (Patcher.mayBeElementClass(b)) sb.append("element ");
        if (Patcher.mayBeRegistryClass(b)) sb.append("registry ");
        if (Patcher2.mayBeModelClass(b)) sb.append("model ");
        if (Patcher2.mayBeBehaviourClass(b)) sb.append("behaviour ");
        if (Patcher2.mayBePlacementClass(b)) sb.append("placement ");
        if (Patcher2.mayBeChatClass(b)) sb.append("(chat-lookalike, later branch) ");
        return sb.length() == 0 ? "none" : sb.toString().trim();
    }
}
