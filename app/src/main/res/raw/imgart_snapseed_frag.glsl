#version 300 es
precision highp float;

in vec2 vUv;
out vec4 fragColor;

uniform sampler2D uSourceTex;
uniform sampler2D uCurveLutTex;
uniform vec2 uTexel;
uniform int uBypass;

// Lens Bokeh
uniform vec2 uFocusUv;
uniform float uApertureRadius;
uniform int uBokehShape; // 0=Round, 1=Hex, 2=ZEISS Swirl

// 1. Tune Image
uniform float uBrightness;
uniform float uContrast;
uniform float uSaturation;
uniform float uAmbiance;
uniform float uHighlights;
uniform float uShadows;
uniform float uWarmth;

// 2. Tonal Contrast
uniform float uToneHigh;
uniform float uToneMid;
uniform float uToneLow;

// 4. Color & Skin Guard
uniform float uVibrance;
uniform float uSkinProtect;

// 5. Color Grade (3-way Split Tone)
uniform vec3 uShadowTint;
uniform vec3 uMidTint;
uniform vec3 uHighlightTint;

// 6. Selective (up to 4 radial pins)
uniform int uPinCount;
uniform vec4 uPinPosRadius[4];
uniform vec2 uPinExtras[4];

// 8. Denoise & 9. Bloom
uniform float uDenoise;
uniform float uBloomStrength;
uniform float uBloomThreshold;

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

float isWarmSkin(vec3 rgb) {
    float maxC = max(rgb.r, max(rgb.g, rgb.b));
    float minC = min(rgb.r, min(rgb.g, rgb.b));
    float warmCond = step(rgb.g, rgb.r) * step(rgb.b, rgb.g);
    float sat = (maxC - minC) / max(maxC, 0.001);
    return warmCond * smoothstep(0.12, 0.55, sat) * smoothstep(0.25, 0.85, rgb.r);
}

vec3 applyDenoise(vec2 uv, vec3 center, float strength) {
    if (strength <= 0.001) return center;
    vec3 sum = center * 4.0;
    float wSum = 4.0;
    vec2 dirs[4] = vec2[](
        vec2(1.0, 0.0), vec2(-1.0, 0.0),
        vec2(0.0, 1.0), vec2(0.0, -1.0)
    );
    for (int i = 0; i < 4; i++) {
        vec3 s = texture(uSourceTex, clamp(uv + dirs[i] * uTexel * 1.5, 0.0, 1.0)).rgb;
        float w = exp(-length(s - center) * 18.0) * strength;
        sum += s * w;
        wSum += w;
    }
    return mix(center, sum / max(wSum, 0.0001), clamp(strength, 0.0, 0.85));
}

vec3 applyOpticalBokeh(vec2 uv, vec3 center) {
    float dist = distance(uv, uFocusUv);
    float coc = clamp(smoothstep(0.14, 0.65, dist) * uApertureRadius, 0.0, 1.0);
    if (coc <= 0.02) return center;

    vec3 accum = vec3(0.0);
    float wSum = 0.0;
    const int SAMPLES = 16;
    float goldenAngle = 2.39996323;
    vec2 centered = uv - vec2(0.5);
    vec2 swirlDir = vec2(-centered.y, centered.x) * (uBokehShape == 2 ? length(centered) * 0.14 : 0.0);

    for (int i = 0; i < SAMPLES; i++) {
        float fi = float(i) + 0.5;
        float r = sqrt(fi / float(SAMPLES)) * coc * 0.018;
        float theta = fi * goldenAngle;
        vec2 offset = vec2(cos(theta), sin(theta)) * r;
        if (uBokehShape == 1) {
            offset *= (0.85 + 0.15 * cos(theta * 6.0));
        } else if (uBokehShape == 2) {
            offset += swirlDir * coc;
        }
        vec3 sColor = texture(uSourceTex, clamp(uv + offset, 0.001, 0.999)).rgb;
        float w = 1.0 + smoothstep(0.75, 1.0, luma(sColor)) * 1.25;
        accum += sColor * w;
        wSum += w;
    }
    return (wSum > 0.0) ? (accum / wSum) : center;
}

void main() {
    vec3 baseCol = texture(uSourceTex, vUv).rgb;
    if (uBypass == 1) {
        fragColor = vec4(baseCol, 1.0);
        return;
    }

    vec3 col = applyOpticalBokeh(vUv, baseCol);
    col = applyDenoise(vUv, col, uDenoise);

    // Warmth
    col.r += uWarmth * 0.08;
    col.b -= uWarmth * 0.08;

    // Shadows & Highlights
    float lum = luma(col);
    float shadowMask = 1.0 - smoothstep(0.0, 0.45, lum);
    float highMask = smoothstep(0.55, 1.0, lum);
    col += shadowMask * uShadows * 0.35 + highMask * uHighlights * 0.35;

    // Ambiance & Tonal Contrast
    vec3 blurApprox = (
        texture(uSourceTex, clamp(vUv + vec2(uTexel.x * 3.0, 0.0), 0.0, 1.0)).rgb +
        texture(uSourceTex, clamp(vUv - vec2(uTexel.x * 3.0, 0.0), 0.0, 1.0)).rgb +
        texture(uSourceTex, clamp(vUv + vec2(0.0, uTexel.y * 3.0), 0.0, 1.0)).rgb +
        texture(uSourceTex, clamp(vUv - vec2(0.0, uTexel.y * 3.0), 0.0, 1.0)).rgb
    ) * 0.25;

    float midMask = clamp(1.0 - abs(lum - 0.5) * 2.0, 0.0, 1.0);
    col += (col - blurApprox) * (uAmbiance * 0.6 + uToneMid * midMask * 0.8 + uToneLow * shadowMask * 0.7 + uToneHigh * highMask * 0.7);

    // Brightness & Contrast
    col = (col - 0.5) * uContrast + 0.5 + uBrightness;

    // Vibrance + Skin Guard
    float sat = max(col.r, max(col.g, col.b)) - min(col.r, min(col.g, col.b));
    vec3 graded = mix(vec3(luma(col)), col, uSaturation * (1.0 + uVibrance * (1.0 - sat)));
    float skinMask = isWarmSkin(col) * uSkinProtect;
    col = mix(graded, mix(col, graded, 0.40), skinMask);

    // 3. Curves LUT
    col.r = texture(uCurveLutTex, vec2(clamp(col.r, 0.0, 1.0), 0.5)).r;
    col.g = texture(uCurveLutTex, vec2(clamp(col.g, 0.0, 1.0), 0.5)).g;
    col.b = texture(uCurveLutTex, vec2(clamp(col.b, 0.0, 1.0), 0.5)).b;

    // 5. Color Grade (3-way Split Tone)
    col += uShadowTint * shadowMask * 0.25 + uMidTint * midMask * 0.22 + uHighlightTint * highMask * 0.25;

    // 6. Selective Pins
    for (int i = 0; i < 4; i++) {
        if (i >= uPinCount) break;
        vec4 pin = uPinPosRadius[i];
        float mask = 1.0 - smoothstep(pin.z * 0.25, pin.z, distance(vUv, pin.xy));
        if (mask > 0.001) {
            vec3 localCol = col + vec3(pin.w * 0.35);
            localCol = mix(vec3(luma(localCol)), localCol, clamp(1.0 + uPinExtras[i].y, 0.0, 2.0));
            localCol = (localCol - 0.5) * clamp(1.0 + uPinExtras[i].x, 0.2, 2.0) + 0.5;
            col = mix(col, localCol, mask);
        }
    }

    // 9. Bloom
    float bLum = luma(baseCol);
    col += max(baseCol - vec3(uBloomThreshold), vec3(0.0)) * smoothstep(uBloomThreshold, 1.0, bLum) * uBloomStrength;

    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
