#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:sample_lightmap.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;

uniform sampler2D Sampler2;

out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;
out vec2 localPos;
out vec2 quadUV;
flat out int effectId;

#define MH_VERSION 5
#moj_import <minecraft:mythichud_utils.glsl>

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);

    int vid = gl_VertexID % 4;
    if (vid == 0) quadUV = vec2(0.0, 0.0);
    else if (vid == 1) quadUV = vec2(0.0, 1.0);
    else if (vid == 2) quadUV = vec2(1.0, 1.0);
    else quadUV = vec2(1.0, 0.0);

    vec4 lm = sample_lightmap(Sampler2, UV2);
    int r = int(round(Color.r * 255.0));
    int g = int(round(Color.g * 255.0));
    int b = int(round(Color.b * 255.0));

    if (r >= 253 && g >= 253 && b <= 2) {
        effectId = 1;
        vertexColor = vec4(1.0, 1.0, 1.0, Color.a) * lm;
    } else if (r >= 253 && g >= 253 && b >= 3 && b <= 7) {
        effectId = 3;
        vertexColor = vec4(1.0, 1.0, 1.0, Color.a) * lm;
    } else if (r >= 253 && g >= 253 && b >= 8 && b <= 14) {
        effectId = 5;
        vertexColor = vec4(1.0, 1.0, 1.0, Color.a) * lm;
    } else if (r >= 61 && r <= 66 && g >= 61 && g <= 66 && b <= 5) {
        effectId = (b >= 2) ? 4 : 2;
        vertexColor = vec4(1.0, 1.0, 1.0, Color.a) * lm;
    } else {
        effectId = 0;
        vertexColor = Color * lm;
    }

    localPos = Position.xy;
    texCoord0 = UV0;

    applyCustomHud();
}
