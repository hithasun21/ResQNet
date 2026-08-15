package com.resqnet.models

/**
 * Priority levels for mesh packet forwarding and DTN queue ordering.
 * Higher ordinal = higher priority for transmission scheduling.
 */
enum class PacketPriority(val level: Int, val label: String) {
    LOW(1, "General Alert"),
    MEDIUM(2, "Medical Help"),
    HIGH(3, "Life-Threatening SOS");

    companion object {
        fun fromLevel(level: Int): PacketPriority =
            entries.find { it.level == level } ?: LOW
    }
}
