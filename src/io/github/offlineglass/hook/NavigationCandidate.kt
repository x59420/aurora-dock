package io.github.offlineglass.hook

import android.view.ViewGroup

// LiquidTab v2.2.0 NavigationFinder.kt 中的数据类原样抽取。
data class NavigationCandidate(val view: ViewGroup, val slotCount: Int, val score: Int)
