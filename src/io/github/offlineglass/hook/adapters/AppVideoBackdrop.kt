package io.github.offlineglass.hook.adapters

/** 上游 TargetAdapter.kt 里的同名数据类，原样搬（抖音采样器快照用）。 */
internal data class AppVideoBackdrop(
    val bitmap: android.graphics.Bitmap,
    val surfaceLeft: Int,
    val surfaceTop: Int,
    val surfaceWidth: Int,
    val surfaceHeight: Int,
    val epoch: Int,
)
