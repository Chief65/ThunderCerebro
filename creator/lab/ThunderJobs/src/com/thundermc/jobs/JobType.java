package com.thundermc.jobs;

import java.util.Locale;

public enum JobType {
    MINERO("minero", "Minero"),
    CAZADOR("cazador", "Cazador"),
    ARTESANO("artesano", "Artesano");

    private final String id;
    private final String defaultDisplayName;

    JobType(String id, String defaultDisplayName) {
        this.id = id;
        this.defaultDisplayName = defaultDisplayName;
    }

    public String getId() {
        return id;
    }

    public String getDefaultDisplayName() {
        return defaultDisplayName;
    }

    public static JobType fromId(String input) {
        if (input == null) return null;
        String norm = input.trim().toLowerCase(Locale.ROOT);
        for (JobType type : values()) {
            if (type.id.equals(norm)) {
                return type;
            }
        }
        return null;
    }
}
