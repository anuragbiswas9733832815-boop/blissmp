package com.blissmp.features.mythical.auratus;

/** Maps legacy display IDs to the command-block model IDs used by the pack. */
final class AuratusDisplayModels {
    private AuratusDisplayModels() { }

    static int modelData(int model) {
        return switch (model) {
            case 12345 -> 4;
            case 12346 -> 6;
            case 12347 -> 5;
            case 12348 -> 3;
            case 12349 -> 2;
            // Updated Skripts use resource-pack model data directly.
            case 2, 3, 4, 5, 6 -> model;
            default -> 0;
        };
    }

    static boolean isShield(int modelData) {
        return modelData == 5 || modelData == 6;
    }
}
