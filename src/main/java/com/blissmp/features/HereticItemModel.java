package com.blissmp.features;

/** Resource-pack selection for newly created Heretic item templates. */
final class HereticItemModel {
    static Integer numericModel(String style) {
        return style != null && style.trim().equalsIgnoreCase("updated") ? 20 : null;
    }
}
