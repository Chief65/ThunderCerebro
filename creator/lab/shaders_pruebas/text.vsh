#version 330
#extension GL_ARB_separate_shader_objects : require

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
#include <minecraft:fog.glsl>
#include <minecraft:sample_lightmap.glsl>
#endif

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
layout(location = 3) in ivec2 UV2;
#endif

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
uniform sampler2D Sampler2;
layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
#endif

layout(location = 2) out vec4 vertexColor;
layout(location = 3) out vec2 texCoord0;
layout(location = 4) out vec2 localPos;
layout(location = 5) out vec2 quadUV;
layout(location = 6) flat out int effectId;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    int vid = gl_VertexIndex % 4;
    if (vid == 0) quadUV = vec2(0.0, 0.0);
    else if (vid == 1) quadUV = vec2(0.0, 1.0);
    else if (vid == 2) quadUV = vec2(1.0, 1.0);
    else quadUV = vec2(1.0, 0.0);

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    vec4 lm = sample_lightmap(Sampler2, UV2);
#else
    vec4 lm = vec4(1.0);
#endif

    int r = int(round(Color.r * 255.0));
    int g = int(round(Color.g * 255.0));
    int b = int(round(Color.b * 255.0));

    if (r >= 253 && g >= 253 && b <= 2) {
        effectId = 1; // VIP+: Gold Star + sweep + stars (#FEFE01)
        vertexColor = vec4(1.0, 1.0, 1.0, Color.a) * lm;
    } else if (r >= 253 && g >= 253 && b >= 3 && b <= 7) {
        effectId = 3; // VIP: Gold Star + sweep only, no stars (#FEFE05)
        vertexColor = vec4(1.0, 1.0, 1.0, Color.a) * lm;
    } else if (r >= 253 && g >= 253 && b >= 8 && b <= 14) {
        effectId = 5; // MVP: Chromatic Rainbow + gleam + stars (#FEFE0A)
        vertexColor = vec4(1.0, 1.0, 1.0, Color.a) * lm;
    } else if (r >= 61 && r <= 66 && g >= 61 && g <= 66 && b <= 5) {
        effectId = (b >= 2) ? 4 : 2; // 2 = gold shadow, 4 = chromatic shadow
        vertexColor = vec4(1.0, 1.0, 1.0, Color.a) * lm;
    } else {
        effectId = 0;
        vertexColor = Color * lm;
    }

#ifdef IS_GUI
    localPos = Position.xy;
#else
    localPos = quadUV * 8.0 + floor(UV0 * 64.0) * 3.0;
#endif
    texCoord0 = UV0;
}
