package org.mnu.shoplite;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class NpcLinkService {

    static class Pending {
        final String shopKey;
        final String displayName;
        Pending(String shopKey, String displayName) { this.shopKey = shopKey; this.displayName = displayName; }
    }

    private final Map<UUID, Pending> selectPending = new HashMap<>();
    private final Map<UUID, Boolean> unselectPending = new HashMap<>();

    // /shop select <name> 후 대기 시작
    public void startSelect(UUID playerId, String shopKey, String displayName) {
        selectPending.put(playerId, new Pending(shopKey, displayName));
        unselectPending.remove(playerId);
    }

    // /shop unselect 후 대기 시작
    public void startUnselect(UUID playerId) {
        unselectPending.put(playerId, Boolean.TRUE);
        selectPending.remove(playerId);
    }

    public boolean hasPending(UUID playerId) {
        return selectPending.containsKey(playerId);
    }
    public Pending consumePending(UUID playerId) {
        return selectPending.remove(playerId);
    }

    public boolean hasUnselectPending(UUID playerId) {
        return unselectPending.containsKey(playerId);
    }
    public void consumeUnselect(UUID playerId) {
        unselectPending.remove(playerId);
    }
}
