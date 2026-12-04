package com.example.engine

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.view.Display
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer

/**
 * AGSL retro & upscaling post-processing filters for the live VM display toolbar.
 * Uses Android RuntimeShader / RenderEffect on API 33+ with graceful no-op fallback on API < 33.
 */
enum class DisplayShaderFilter(
    val id: String,
    val label: String,
    val shortBadge: String,
    val description: String
) {
    OFF(
        id = "OFF",
        label = "Off (Native)",
        shortBadge = "Native",
        description = "Direct zero-overhead hardware framebuffer blit"
    ),
    CRISP_SHARPNESS(
        id = "CRISP_SHARPNESS",
        label = "Crisp Sharpness",
        shortBadge = "Sharp",
        description = "AGSL 5-tap unsharp mask for razor-sharp guest text and UI"
    ),
    CRT_SCANLINES(
        id = "CRT_SCANLINES",
        label = "CRT Scanlines",
        shortBadge = "CRT",
        description = "Classic CRT scanlines, subtle curvature vignette, and RGB shadow mask"
    ),
    GREEN_PHOSPHOR(
        id = "GREEN_PHOSPHOR",
        label = "Retro Green Phosphor",
        shortBadge = "P31 Green",
        description = "Monochrome P31 green terminal phosphor glow with fine scanlines"
    ),
    AMBER_PHOSPHOR(
        id = "AMBER_PHOSPHOR",
        label = "Retro Amber Phosphor",
        shortBadge = "P3 Amber",
        description = "Warm P3 amber vintage workstation phosphor with subtle bloom"
    );

    companion object {
        fun fromId(id: String?): DisplayShaderFilter {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: OFF
        }

        fun isAgslSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean {
            return sdkInt >= Build.VERSION_CODES.TIRAMISU
        }
    }
}

object AgslDisplayShaderFactory {

    private const val CRISP_SHARPNESS_AGSL = """
        uniform shader content;
        uniform float2 iResolution;
        half4 main(float2 fragCoord) {
            half4 center = content.eval(fragCoord);
            half4 n = content.eval(fragCoord + float2(0.0, -1.0));
            half4 s = content.eval(fragCoord + float2(0.0, 1.0));
            half4 e = content.eval(fragCoord + float2(1.0, 0.0));
            half4 w = content.eval(fragCoord + float2(-1.0, 0.0));
            half4 blurred = (n + s + e + w) * 0.25;
            half3 sharp = clamp(center.rgb + (center.rgb - blurred.rgb) * 0.72, 0.0, 1.0);
            return half4(sharp, center.a);
        }
    """

    private const val CRT_SCANLINES_AGSL = """
        uniform shader content;
        uniform float2 iResolution;
        half4 main(float2 fragCoord) {
            half4 c = content.eval(fragCoord);
            float scan = 0.84 + 0.16 * sin(fragCoord.y * 3.14159);
            float mask = 0.94 + 0.06 * sin(fragCoord.x * 2.09439);
            float2 uv = fragCoord / max(iResolution, float2(1.0, 1.0));
            float2 d = uv - float2(0.5, 0.5);
            float vignette = clamp(1.0 - dot(d, d) * 0.55, 0.65, 1.0);
            half3 rgb = clamp(c.rgb * half(scan * mask * vignette) * half(1.08), 0.0, 1.0);
            return half4(rgb, c.a);
        }
    """

    private const val GREEN_PHOSPHOR_AGSL = """
        uniform shader content;
        uniform float2 iResolution;
        half4 main(float2 fragCoord) {
            half4 c = content.eval(fragCoord);
            half lum = dot(c.rgb, half3(0.299, 0.587, 0.114));
            float scan = 0.82 + 0.18 * sin(fragCoord.y * 3.14159);
            half boosted = clamp(pow(lum, half(0.88)) * half(scan * 1.15), 0.0, 1.0);
            half3 phosphor = half3(boosted * half(0.14), boosted, boosted * half(0.28));
            return half4(phosphor, c.a);
        }
    """

    private const val AMBER_PHOSPHOR_AGSL = """
        uniform shader content;
        uniform float2 iResolution;
        half4 main(float2 fragCoord) {
            half4 c = content.eval(fragCoord);
            half lum = dot(c.rgb, half3(0.299, 0.587, 0.114));
            float scan = 0.84 + 0.16 * sin(fragCoord.y * 3.14159);
            half boosted = clamp(pow(lum, half(0.88)) * half(scan * 1.16), 0.0, 1.0);
            half3 phosphor = half3(boosted, boosted * half(0.66), boosted * half(0.08));
            return half4(phosphor, c.a);
        }
    """

    fun buildPlatformRenderEffect(
        filter: DisplayShaderFilter,
        widthPx: Float,
        heightPx: Float
    ): RenderEffect? {
        if (filter == DisplayShaderFilter.OFF) return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val shaderSrc = when (filter) {
            DisplayShaderFilter.OFF -> return null
            DisplayShaderFilter.CRISP_SHARPNESS -> CRISP_SHARPNESS_AGSL
            DisplayShaderFilter.CRT_SCANLINES -> CRT_SCANLINES_AGSL
            DisplayShaderFilter.GREEN_PHOSPHOR -> GREEN_PHOSPHOR_AGSL
            DisplayShaderFilter.AMBER_PHOSPHOR -> AMBER_PHOSPHOR_AGSL
        }
        return try {
            val shader = RuntimeShader(shaderSrc)
            shader.setFloatUniform(
                "iResolution",
                widthPx.coerceAtLeast(1f),
                heightPx.coerceAtLeast(1f)
            )
            RenderEffect.createRuntimeShaderEffect(shader, "content")
        } catch (_: Throwable) {
            // Safe ColorMatrix fallback on API 33+ GPUs if AGSL shader compilation fails
            when (filter) {
                DisplayShaderFilter.GREEN_PHOSPHOR -> {
                    val cm = ColorMatrix(
                        floatArrayOf(
                            0.05f, 0.12f, 0.03f, 0f, 0f,
                            0.30f, 0.65f, 0.15f, 0f, 0f,
                            0.08f, 0.18f, 0.06f, 0f, 0f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm))
                }
                DisplayShaderFilter.AMBER_PHOSPHOR -> {
                    val cm = ColorMatrix(
                        floatArrayOf(
                            0.35f, 0.68f, 0.15f, 0f, 0f,
                            0.20f, 0.44f, 0.08f, 0f, 0f,
                            0.02f, 0.05f, 0.02f, 0f, 0f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm))
                }
                else -> null
            }
        }
    }
}

fun Modifier.applyDisplayShaderFilter(
    filter: DisplayShaderFilter,
    widthPx: Float,
    heightPx: Float
): Modifier {
    if (filter == DisplayShaderFilter.OFF || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return this
    }
    val platformEffect = AgslDisplayShaderFactory.buildPlatformRenderEffect(filter, widthPx, heightPx)
        ?: return this
    return this.graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
        renderEffect = platformEffect.asComposeRenderEffect()
    }
}

/**
 * Android 15/16 Adaptive Refresh Rate (ARR) frame-rate tier selector.
 * Matches display refresh rate dynamically to live VNC/VirGL FPS (30 / 60 / 120 Hz)
 * to minimize heat and battery drain while preserving smooth motion when needed.
 */
object AdaptiveRefreshRateHelper {

    fun selectOptimalRefreshTierHz(
        liveFps: Int,
        configuredTargetFps: Int,
        arrSyncEnabled: Boolean,
        supportedRatesHz: List<Float> = listOf(30f, 60f, 120f)
    ): Int {
        val maxSupported = supportedRatesHz.maxOrNull()?.toInt()?.coerceIn(30, 144) ?: 120
        val baseCap = configuredTargetFps.coerceIn(30, maxSupported)
        if (!arrSyncEnabled) return baseCap

        val desired = when {
            liveFps <= 0 -> 30
            liveFps <= 32 -> 30
            liveFps <= 64 -> 60
            else -> 120
        }.coerceAtMost(baseCap)

        // Snap to closest supported panel rate >= desired when panel exposes discrete modes
        val discrete = supportedRatesHz
            .map { it.toInt() }
            .filter { it in 24..144 }
            .distinct()
            .sorted()
        if (discrete.isEmpty()) return desired
        return discrete.firstOrNull { it >= desired } ?: discrete.last()
    }

    fun isDisplayArrSupported(display: Display?): Boolean {
        if (display == null) return false
        return if (Build.VERSION.SDK_INT >= 36) {
            try {
                display.hasArrSupport()
            } catch (_: Throwable) {
                false
            }
        } else {
            false
        }
    }
}
