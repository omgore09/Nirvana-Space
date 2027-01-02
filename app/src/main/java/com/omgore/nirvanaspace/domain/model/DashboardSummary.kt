package com.omgore.nirvanaspace.domain.model

import com.omgore.nirvanaspace.core.bluetooth.AncMode

data class DashboardSummary(
    val deviceName: String?,
    val isConnected: Boolean,
    val isTws: Boolean = false,
    val formFactorLabel: String = "Headset",
    val connectionLabel: String,
    val leftBattery: Int?,
    val rightBattery: Int?,
    val caseBattery: Int?,
    val overallBattery: Int?,
    val audioOutputLabel: String,
    val ancModeLabel: String,
    val ancSupported: Boolean,
    val ancMode: AncMode?,
    val signalQualityLabel: String
)
