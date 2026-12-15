#version 330

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
#moj_import <minecraft:fog.glsl>
#endif

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>

uniform sampler2D Sampler0;

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
in float sphericalVertexDistance;
in float cylindricalVertexDistance;
#endif

in vec4 vertexColor;
in vec2 texCoord0;
in vec2 localPos;
in vec2 quadUV;
flat in int effectId;

out vec4 fragColor;

float hash1(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
}

bool computeThunderEffect(vec4 texColor, out vec4 outColor) {
    if (effectId == 0) {
        return false;
    }
    if (effectId == 2 || effectId == 4) {
        vec3 sh = (effectId == 4) ? vec3(0.22, 0.32, 0.48) : vec3(0.14, 0.05, 0.01);
        outColor = vec4(sh, texColor.a * vertexColor.a) * ColorModulator;
        return true;
    }

    float t = GameTime * 7200.0;

    if (texColor.a >= 0.1) {
        vec3 rgb;
        if (effectId == 5) {
            vec3 dcTop = vec3(1.000, 1.000, 1.000);
            vec3 dcMid = vec3(0.902, 0.945, 1.000);
            vec3 dcLow = vec3(0.737, 0.831, 0.949);

            float y = clamp(quadUV.y, 0.0, 1.0);
            if (y < 0.45) {
                rgb = mix(dcTop, dcMid, y / 0.45);
            } else {
                rgb = mix(dcMid, dcLow, (y - 0.45) / 0.55);
            }

            float sweep = mod(localPos.x * 0.18 + localPos.y * 0.10 - t * 1.3, 12.0);
            if (sweep < 2.2) {
                float boost = 1.0 - abs(sweep - 1.1) / 1.1;
                rgb = mix(rgb, vec3(1.0), boost * 0.95);
            }
        } else {
            vec3 colTop = vec3(1.000, 0.973, 0.769);
            vec3 colHi  = vec3(1.000, 0.890, 0.360);
            vec3 colMid = vec3(0.961, 0.678, 0.125);
            vec3 colLow = vec3(0.760, 0.410, 0.035);

            float y = clamp(quadUV.y, 0.0, 1.0);
            if (y < 0.22) {
                rgb = mix(colTop, colHi, y / 0.22);
            } else if (y < 0.55) {
                rgb = mix(colHi, colMid, (y - 0.22) / 0.33);
            } else {
                rgb = mix(colMid, colLow, (y - 0.55) / 0.45);
            }

            float sweep = mod(localPos.x * 0.16 + localPos.y * 0.10 - t * 1.1, 14.0);
            if (sweep < 2.2) {
                float boost = 1.0 - abs(sweep - 1.1) / 1.1;
                rgb = mix(rgb, vec3(1.0, 1.0, 0.96), boost * 0.85);
            }
        }
        outColor = vec4(rgb, texColor.a * vertexColor.a) * ColorModulator;
        return true;
    }

    if (effectId == 3) {
        outColor = vec4(0.0);
        return true;
    }

    vec2 starPos = vec2(localPos.x, localPos.y + t * 0.70) * 1.35;
    vec2 cell = floor(starPos / 5.0);
    vec2 sub = floor(mod(starPos, 5.0));
    float rnd = hash1(cell);

    if (rnd < 0.78) {
        outColor = vec4(0.0);
        return true;
    }

    float fade = 0.5 + 0.5 * sin(t * 0.9 + rnd * 31.4159);
    if (fade < 0.20) {
        outColor = vec4(0.0);
        return true;
    }

    int dx = int(abs(sub.x - 2.0));
    int dy = int(abs(sub.y - 2.0));
    vec4 spColor = vec4(0.0);
    vec3 armCol = (effectId == 5)
        ? vec3(0.68, 0.93, 1.00)
        : vec3(0.84, 0.83, 0.94);

    if (dx == 0 && dy == 0) {
        spColor = vec4(1.0, 1.0, 1.0, 0.85 * fade * vertexColor.a);
    } else if ((dx == 1 && dy == 0) || (dx == 0 && dy == 1)) {
        spColor = vec4(armCol, 0.50 * fade * vertexColor.a);
    }

    outColor = spColor * ColorModulator;
    return true;
}

void main() {
#ifdef IS_GRAYSCALE
    vec4 texColor = texture(Sampler0, texCoord0).rrrr;
#else
    vec4 texColor = texture(Sampler0, texCoord0);
#endif

    vec4 color;
    if (!computeThunderEffect(texColor, color)) {
#ifdef IS_SEE_THROUGH
        color = texColor * vertexColor;
#else
        color = texColor * vertexColor * ColorModulator;
#endif
    }

    if (color.a < 0.1) {
        discard;
    }

#ifdef IS_SEE_THROUGH
    fragColor = color * ((effectId == 0) ? ColorModulator : vec4(1.0));
#elif defined(IS_GUI)
    fragColor = color;
#else
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
#endif
}
