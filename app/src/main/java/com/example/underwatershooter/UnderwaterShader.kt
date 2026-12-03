package com.example.underwatershooter

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import org.intellij.lang.annotations.Language

@Language("AGSL")
private const val UNDERWATER_WAVE_BLUR_SHADER = """
    uniform shader content;
    uniform float2 resolution;
    uniform float time;

    half4 sampleDistorted(float2 uv) {
        float waveX = sin(uv.y * 14.0 + time * 2.4) * 0.014
                    + cos(uv.y * 27.0 - time * 1.7) * 0.006;
        float waveY = cos(uv.x * 12.0 + time * 2.0) * 0.014
                    + sin(uv.x * 23.0 + time * 1.5) * 0.006;

        float2 distortedUv = clamp(uv + float2(waveX, waveY), float2(0.002), float2(0.998));
        return content.eval(distortedUv * resolution);
    }

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / resolution;
        float2 texel = float2(3.5, 3.5) / resolution;

        half4 sum = half4(0.0);
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                float2 offset = float2(float(x), float(y)) * texel;
                sum += sampleDistorted(uv + offset);
            }
        }

        half4 color = sum / 9.0;
        half3 waterTint = half3(0.75, 0.95, 1.05);
        return half4(color.rgb * waterTint, color.a);
    }
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
fun Modifier.underwaterWaveBlur(
    widthPx: Float,
    heightPx: Float,
    timeSec: Float
): Modifier = this.graphicsLayer {
    if (widthPx > 0f && heightPx > 0f) {
        val shader = RuntimeShader(UNDERWATER_WAVE_BLUR_SHADER).apply {
            setFloatUniform("resolution", widthPx, heightPx)
            setFloatUniform("time", timeSec)
        }
        renderEffect = RenderEffect
            .createRuntimeShaderEffect(shader, "content")
            .asComposeRenderEffect()
    }
}
