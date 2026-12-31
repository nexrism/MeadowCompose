#version 330
// SPDX-License-Identifier: LGPL-3.0-only
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

// Every UI primitive is one quad of this format. See QuadBatch.kt for the packing.
layout(location = 0) in vec3 Position;  // xy: GUI units, z: physical pixels per GUI unit
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;       // shapes: pixels from the box center, textures: texture coordinate
layout(location = 3) in ivec2 UV1;      // rounded clip box: left, top in physical pixels
layout(location = 4) in ivec2 UV2;      // rounded clip box: right, bottom
layout(location = 5) in vec2 UV3;       // shapes: half size, shadows: half size and offset packed together
layout(location = 6) in vec4 Normal;    // x: mode, yz: clip radius
layout(location = 7) in float LineWidth; // corner radius and stroke width (or shadow blur) packed together

layout(location = 0) out vec4 vColor;
layout(location = 1) out vec2 vCoord;
layout(location = 2) out vec2 vPixel;
layout(location = 3) flat out vec4 vClip;   // center, half size
layout(location = 4) flat out vec4 vParams; // mode, clip radius, corner radius, stroke or blur
layout(location = 5) flat out vec4 vBox;    // half size, shadow offset

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position.xy, 0.0, 1.0);

    vColor = vec4(Color.rgb * Color.a, Color.a);
    vCoord = UV0;
    vPixel = Position.xy * Position.z;

    vec2 clipMin = vec2(UV1);
    vec2 clipMax = vec2(UV2);
    vClip = vec4((clipMin + clipMax) * 0.5, (clipMax - clipMin) * 0.5);

    vec3 bytes = floor(Normal.xyz * 127.0 + 0.5);
    float radius = floor(LineWidth / 4096.0);
    vParams = vec4(bytes.x, bytes.y + bytes.z * 128.0, radius / 8.0, (LineWidth - radius * 4096.0) / 64.0);

    if (bytes.x == 1.0) {
        vec2 size = floor(UV3 / 2048.0);
        vBox = vec4(size * 0.5, (UV3 - size * 2048.0 - 1024.0) / 4.0);
    } else {
        vBox = vec4(UV3, 0.0, 0.0);
    }
}
