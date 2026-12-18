package io.github.offlineglass.rendering

/** Aurora shim：只保留 TargetAdapter 默认值引用的上游常数（v2.2.0 原值），
 *  上游倾斜折射渲染器本体不搬（Aurora Dock 用 Kyant 玻璃）。 */
internal object PostureGlass {
    const val STRENGTH = 0.45f
    const val REFRACTION_SCALE = 1.25f
    const val SHADOW_STRENGTH = 1.8f
}
