package com.thunderstudios.probe.bot;

public enum ScenarioType {
    IDLE_JOIN("Join/Quit wave churn (memory & DB login/logout stress)"),
    MOVEMENT_ARENA("Shared-chunk movement, jumping & region checks"),
    GUI_STRESS("Open configured GUIs/DeluxeMenus, rapid clicks & item-leak verification"),
    COMMAND_BURST("Concurrent command bursts & Vault economy invariant audit"),
    COMBAT_PVE("PvE combat & damage listeners inside arena"),
    FULL_RPG("Mixed realistic workload (movement + commands + GUIs + PvE + churn)");

    private final String description;

    ScenarioType(String description) {
        this.description = description;
    }

    public String getDescription() { return description; }

    public static ScenarioType parse(String raw) {
        if (raw == null) return null;
        try {
            return ScenarioType.valueOf(raw.trim().toUpperCase().replace('-', '_'));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
