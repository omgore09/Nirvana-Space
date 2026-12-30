package com.omgore.nirvanaspace.core.bluetooth

enum class AncMode(val displayName: String, val shortLabel: String, val description: String) {
    ANC("Active Noise Cancellation", "ANC", "Reduces low-frequency ambient sound"),
    AMBIENT("Ambient Sound", "Ambient", "Lets outside voices and surroundings pass through"),
    ADAPTIVE("Adaptive", "Adaptive", "Balances noise cancellation with your environment"),
    OFF("Off", "Off", "Standard passive sound isolation")
}

sealed interface AncControlResult {
    data class Applied(val mode: AncMode) : AncControlResult
    data class Unsupported(val reason: String) : AncControlResult
    data class Failed(val message: String) : AncControlResult
}
