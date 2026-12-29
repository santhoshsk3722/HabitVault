package com.habitvault.app.domain.model

enum class HabitIcon(val key: String, val label: String) {
    CHECK("check", "Check"),
    DROP("drop", "Hydrate"),
    FLAME("flame", "Energy"),
    BOOK("book", "Read"),
    HEART("heart", "Health"),
    BOLT("bolt", "Focus"),
    MOON("moon", "Sleep"),
    STAR("star", "Goal");

    companion object {
        fun fromKey(key: String): HabitIcon =
            entries.firstOrNull { it.key == key } ?: CHECK
    }
}

enum class HabitColor(val key: String, val label: String) {
    TEAL("teal", "Teal"),
    BLUE("blue", "Blue"),
    INDIGO("indigo", "Indigo"),
    EMERALD("emerald", "Emerald"),
    AMBER("amber", "Amber"),
    CORAL("coral", "Coral"),
    ROSE("rose", "Rose"),
    SLATE("slate", "Slate");

    companion object {
        fun fromKey(key: String): HabitColor =
            entries.firstOrNull { it.key == key } ?: TEAL
    }
}
