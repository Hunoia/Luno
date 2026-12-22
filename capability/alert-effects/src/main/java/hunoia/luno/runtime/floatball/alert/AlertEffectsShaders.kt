package hunoia.luno.runtime.floatball.alert

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** 圆角矩形周长参数化（顺时针，顶缘左端为 0，0..1）：边缘取色 / 流光定位共用。 */
private const val PERIMETER_FN = """
    float perimeterParam(float2 p, float2 halfSize, float r) {
        float sx = halfSize.x - r;
        float sy = halfSize.y - r;
        float arc = 1.57079632 * r;
        float sx2 = 2.0 * sx;
        float sy2 = 2.0 * sy;
        if (p.y <= -sy && abs(p.x) <= sx) {
            return p.x + sx;
        }
        if (p.x >= sx && abs(p.y) <= sy) {
            return sx2 + arc + (p.y + sy);
        }
        if (p.y >= sy && abs(p.x) <= sx) {
            return sx2 + arc + sy2 + arc + (sx - p.x);
        }
        if (p.x <= -sx && abs(p.y) <= sy) {
            return sx2 + arc + sy2 + arc + sx2 + arc + (sy - p.y);
        }
        if (p.x > sx && p.y < -sy) {
            float ang = atan(p.y + sy, p.x - sx);
            return sx2 + (ang + 1.57079632) * r;
        }
        if (p.x > sx && p.y > sy) {
            float ang = atan(p.y - sy, p.x - sx);
            return sx2 + arc + sy2 + ang * r;
        }
        if (p.x < -sx && p.y > sy) {
            float ang = atan(p.y - sy, p.x + sx);
            return sx2 + arc + sy2 + arc + sx2 + (ang - 1.57079632) * r;
        }
        float ang = atan(p.y + sy, p.x + sx);
        return sx2 + arc + sy2 + arc + sx2 + arc + sy2 + (ang + 3.14159265) * r;
    }
"""

/**
 * 屏幕边缘呼吸光的 AGSL 距离场 shader：到圆角矩形屏缘的符号距离做指数衰减，
 * 辉光连续贴合圆角。颜色按周长采样调色板（多色 = 沿边缘渐变）。
 */
internal const val EDGE_GLOW_SHADER = """
    uniform float2 resolution;
    uniform float cornerRadius;
    uniform float falloff;
    uniform float outerFalloff;
    uniform float hardness;
    uniform float intensity;
    $PALETTE_DECL
    $PERIMETER_FN

    half4 main(float2 fragCoord) {
        float2 halfSize = resolution * 0.5;
        float2 p = fragCoord - halfSize;
        float2 q = abs(p) - (halfSize - float2(cornerRadius));
        float dist = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - cornerRadius;
        float inward = max(-dist, 0.0) / falloff;
        float outward = max(dist, 0.0) / outerFalloff;
        float glow = exp(-pow(inward, hardness)) * exp(-outward);
        float len = 4.0 * (halfSize.x - cornerRadius) + 4.0 * (halfSize.y - cornerRadius) +
            6.2831853 * cornerRadius;
        float s = perimeterParam(p, halfSize, cornerRadius) / max(len, 1.0);
        half4 col = paletteAt(s);
        half a = half(glow * intensity);
        return half4(col.rgb * a, a);
    }
"""

/**
 * 屏幕边缘流光的 AGSL shader：在呼吸光深度衰减的基础上，用圆角矩形**周长参数化**
 * 放一道沿屏缘环绕的高斯亮带；主带后随更宽更暗的拖尾。颜色按周长采样调色板；
 * 单色 + 双色模式走 [color0] / [color1] 回退（未选调色板时的主/次色）。
 */
internal const val EDGE_FLOW_SHADER = """
    uniform float2 resolution;
    uniform float cornerRadius;
    uniform float falloff;
    uniform float outerFalloff;
    uniform float hardness;
    uniform float intensity;
    uniform float headPos;
    uniform float headPos2;
    uniform float coreSigma;
    uniform float tailAmount;
    uniform float trailAlpha;
    uniform float tailPower;
    uniform float headBoost;
    uniform float trailDir;
    uniform float dualOffset;
    uniform float noiseAmount;
    layout(color) uniform half4 color0;
    layout(color) uniform half4 color1;
    $PALETTE_DECL
    $PERIMETER_FN

    float bandGlow(float s, float c, float sigma) {
        float d = abs(s - c);
        d = min(d, 1.0 - d);
        float sn = d / max(sigma, 1e-5);
        return exp(-0.5 * sn * sn);
    }

    // 单侧拖尾：只覆盖头后方 tailAmount 的弧长，超出即 0。
    // 与 CPU 端 bandProfile 同口径——不再用高斯 sigma，避免拖尾绕整圈成一圈常亮光。
    float bandTail(float s, float head, float dir, float amount, float power, float alpha) {
        if (amount <= 0.0001) return 0.0;
        float back = fract((s - head) * dir + 1.0);
        if (back >= amount) return 0.0;
        float k = 1.0 - back / amount;
        return pow(k, max(power, 0.5)) * alpha;
    }

    float hash1(float n) {
        return fract(sin(n * 12.9898) * 43758.5453);
    }

    half4 main(float2 fragCoord) {
        float2 halfSize = resolution * 0.5;
        float2 p = fragCoord - halfSize;
        float2 q = abs(p) - (halfSize - float2(cornerRadius));
        float dist = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - cornerRadius;
        float len = 4.0 * (halfSize.x - cornerRadius) + 4.0 * (halfSize.y - cornerRadius) +
            6.2831853 * cornerRadius;
        float s = perimeterParam(p, halfSize, cornerRadius) / max(len, 1.0);
        // 噪声按弧长分段抖动：shader 不再因为 noise 被整体降级到 CPU。
        if (noiseAmount > 0.001) {
            float n = hash1(floor(s * 48.0)) - 0.5;
            dist += n * noiseAmount * falloff * 1.8;
        }
        float inward = max(-dist, 0.0) / max(falloff, 1.0);
        float outward = max(dist, 0.0) / max(outerFalloff, 1.0);
        float depth = exp(-pow(inward, max(hardness, 0.5))) * exp(-outward);
        float3 outRgb = float3(0.0);
        float outA = 0.0;

        float head = bandGlow(s, headPos, coreSigma);
        float aB = (head + bandTail(s, headPos, trailDir, tailAmount, tailPower, trailAlpha)) *
            depth * intensity * (1.0 + headBoost * head);
        half4 cB = paletteCount > 1.5 ? paletteAt(headPos) : palette0;
        outRgb += cB.rgb * aB;
        outA += aB;

        if (dualOffset < 1.0) {
            float head2 = bandGlow(s, headPos2, coreSigma);
            float a2 =
                (head2 + bandTail(s, headPos2, -trailDir, tailAmount, tailPower, trailAlpha)) *
                depth * intensity;
            half4 c2 = paletteCount > 1.5 ? paletteAt(headPos2) : palette0;
            outRgb += c2.rgb * a2;
            outA += a2;
        }
        return half4(outRgb, outA);
    }
"""

/**
 * 边缘波纹的 AGSL shader：圆角矩形周长参数化 + 等距波峰的高斯条带。
 *
 * 与 CPU 回退共用同一份参数口径：波峰数、sigma（波峰宽度）、行进位置。
 * 用「到最近波峰的周长距离」解析式，不写循环（`x = (s - head) * N` 取最近整数）。
 */
internal const val EDGE_RIPPLE_SHADER = """
    uniform float2 resolution;
    uniform float cornerRadius;
    uniform float inset;
    uniform float crestCount;
    uniform float sigma;
    uniform float headPos;
    uniform float bandWidth;
    uniform float hardness;
    uniform float intensity;
    $PALETTE_DECL
    $PERIMETER_FN

    half4 main(float2 fragCoord) {
        float2 halfSize = resolution * 0.5 - float2(inset);
        float2 p = fragCoord - resolution * 0.5;
        float2 q = abs(p) - (halfSize - float2(cornerRadius));
        float dist = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - cornerRadius;
        float inward = max(-dist, 0.0) / max(bandWidth, 1.0);
        float outward = max(dist, 0.0) / max(bandWidth * 0.5, 1.0);
        float depth = exp(-pow(inward, max(hardness, 0.5))) * exp(-outward);
        float len = 4.0 * (halfSize.x - cornerRadius) + 4.0 * (halfSize.y - cornerRadius) +
            6.2831853 * cornerRadius;
        float s = perimeterParam(p, halfSize, cornerRadius) / max(len, 1.0);
        float x = (s - headPos) * max(crestCount, 1.0);
        float nearest = floor(x + 0.5);
        float minD = abs(x - nearest) / max(crestCount, 1.0);
        float sn = minD / max(sigma, 1e-5);
        float wave = exp(-0.5 * sn * sn);
        half a = half(wave * depth * intensity);
        half4 col = paletteAt(s);
        return half4(col.rgb * a, a);
    }
"""
