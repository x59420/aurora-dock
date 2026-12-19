package io.github.offlineglass.hook.adapters

/** 视频采样帧（供 Aurora Dock 玻璃采样，不是上游玻璃面）。 */
internal data class AppVideoBackdrop(
    val bitmap: android.graphics.Bitmap,
    val surfaceLeft: Int,
    val surfaceTop: Int,
    val surfaceWidth: Int,
    val surfaceHeight: Int,
    val epoch: Int,
)
