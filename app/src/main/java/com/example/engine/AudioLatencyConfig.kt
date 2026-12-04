package com.example.engine

enum class AudioLatencyMode(val id: String, val label: String, val subtitle: String) {
    LOW_LATENCY(
        id = "LOW_LATENCY",
        label = "Low Latency",
        subtitle = "Minimal buffer for snappy click/game SFX"
    ),
    SMOOTH_ANTI_CRACKLE(
        id = "SMOOTH_ANTI_CRACKLE",
        label = "Smooth / Anti-Crackle",
        subtitle = "Larger PCM ring buffer to stop stuttering under heavy CPU load"
    );

    companion object {
        fun fromId(raw: String?): AudioLatencyMode =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: LOW_LATENCY
    }
}
