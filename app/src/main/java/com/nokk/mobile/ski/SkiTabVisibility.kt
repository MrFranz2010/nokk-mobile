package com.nokk.mobile.ski

fun shouldShowSkiTab(
    alwaysShow: Boolean,
    sessionActive: Boolean,
    month: Int, // 1..12
): Boolean {
    if (alwaysShow) return true
    if (sessionActive) return true
    return month in listOf(12, 1, 2, 3, 4)
}