package org.mnu.jobPlugin;

public enum PlayerMode {
    COMBAT("전투 모드"),
    LIFE("생활 모드");

    private final String displayName;

    PlayerMode(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}