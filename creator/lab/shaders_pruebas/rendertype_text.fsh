#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>

uniform sampler2D Sampler0;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;
in vec2 localPos;
in vec2 quadUV;
flat in int effectId;

out vec4 fragColor;

float hash1(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
}

vec3 chromaticColor(float hue) {
    return 0.56 + 0.44 * cos(6.28318 * (hue + vec3(0.00, 0.33, 0.67)));
}

void main() {
    vec4 tex = texture(Sampler0, texCoord0);

    if (effectId == 0) {
        vec4 color = tex * vertexColor * ColorModulator;
        if (color.a < 0.1) discard;
        fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
        return;
    }

    if (effectId == 2 || effectId == 4) {
        if (tex.a < 0.1) discard;
        vec3 sh = (effectId == 4) ? vec3(0.22, 0.32, 0.48) : vec3(0.24, 0.15, 0.01);
        vec4 shadowCol = vec4(sh, tex.a * vertexColor.a) * ColorModulator;
        fragColor = apply_fog(shadowCol, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
        return;
    }

    float t = GameTime * 7200.0;

    if (tex.a >= 0.1) {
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
            vec3 colTop = vec3(1.000, 0.985, 0.720);
            vec3 colHi  = vec3(1.000, 0.935, 0.250);
            vec3 colMid = vec3(1.000, 0.820, 0.060);
            vec3 colLow = vec3(0.960, 0.650, 0.020);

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

        vec4 outCol = vec4(rgb, tex.a * vertexColor.a) * ColorModulator;
        fragColor = apply_fog(outCol, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
        return;
    }

    if (effectId == 3) discard;

    vec2 starPos = vec2(localPos.x, localPos.y + t * 0.70) * 1.35;
    vec2 cell = floor(starPos / 5.0);
    vec2 sub = floor(mod(starPos, 5.0));
    float rnd = hash1(cell);

    if (rnd < 0.78) discard;

    float fade = 0.5 + 0.5 * sin(t * 0.9 + rnd * 31.4159);
    if (fade < 0.20) discard;

    int dx = int(abs(sub.x - 2.0));
    int dy = int(abs(sub.y - 2.0));
    vec3 armCol = (effectId == 5)
        ? vec3(0.68, 0.93, 1.00)
        : vec3(0.84, 0.83, 0.94);

    if (dx == 0 && dy == 0) {
        fragColor = vec4(1.0, 1.0, 1.0, 0.85 * fade * vertexColor.a);
        return;
    }
    if ((dx == 1 && dy == 0) || (dx == 0 && dy == 1)) {
        fragColor = vec4(armCol, 0.50 * fade * vertexColor.a);
        return;
    }

    discard;
}
