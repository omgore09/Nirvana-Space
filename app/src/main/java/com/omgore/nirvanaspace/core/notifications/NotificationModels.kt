package com.omgore.nirvanaspace.core.notifications

data class InstalledAppSummary(
    val packageName: String,
    val label: String,
    val isSelected: Boolean
)
