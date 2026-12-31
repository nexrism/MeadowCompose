#version 330
// SPDX-License-Identifier: LGPL-3.0-only
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0; // coverage atlas: glyphs and icons
uniform sampler2D Sampler1; // current image

layout(location = 0) in vec4 vColor;
layout(location = 1) in vec2 vCoord;
layout(location = 2) in vec2 vPixel;
layout(location = 3) flat in vec4 vClip;
layout(location = 4) flat in vec4 vParams;
layout(location = 5) flat in vec4 vBox;

layout(location = 0) out vec4 fragColor;

const int SHAPE = 0;
const int SHADOW = 1;
const int GLYPH = 2;
const int IMAGE = 3;
const int IMAGE_PREMULTIPLIED = 4;
const int IMAGE_PIXELATED = 5;
const int IMAGE_AS_GLYPH = 6;

float roundBox(vec2 p, vec2 halfSize, float radius) {
    vec2 q = abs(p) - halfSize + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
}

vec2 erf2(vec2 x) {
    vec2 a = abs(x);
    vec2 r = 1.0 + (0.278393 + (0.230389 + 0.078108 * a * a) * a) * a;
    r *= r;
    return sign(x) * (1.0 - 1.0 / (r * r));
}

// A box blurred by a Gaussian has an exact solution along x; along y the rounded outline is sampled.
float blurredBox(vec2 p, vec2 halfSize, float radius, float sigma) {
    float low = clamp(-3.0 * sigma, p.y - halfSize.y, p.y + halfSize.y);
    float high = clamp(3.0 * sigma, p.y - halfSize.y, p.y + halfSize.y);
    const int STEPS = 6;
    float stepSize = (high - low) / float(STEPS);
    float total = 0.0;
    for (int i = 0; i < STEPS; i++) {
        float y = low + (float(i) + 0.5) * stepSize;
        float d = min(halfSize.y - radius - abs(p.y - y), 0.0);
        float halfWidth = halfSize.x - radius + sqrt(max(0.0, radius * radius - d * d));
        vec2 edges = 0.5 + 0.5 * erf2((p.x + vec2(-halfWidth, halfWidth)) * (0.70710678 / sigma));
        total += (edges.y - edges.x) * exp(-y * y / (2.0 * sigma * sigma)) / (2.50662827 * sigma) * stepSize;
    }
    return total;
}

vec4 premultiply(vec4 color) {
    return vec4(color.rgb * color.a, color.a);
}

// Averages several samples when an image is drawn smaller than its size, which avoids shimmering.
vec4 sampleImage(vec2 uv, vec2 dx, vec2 dy, bool premultiplied) {
    vec2 size = vec2(textureSize(Sampler1, 0));
    int count = int(clamp(ceil(max(length(dx * size), length(dy * size)) - 0.01), 1.0, 6.0));
    vec4 sum = vec4(0.0);
    for (int y = 0; y < count; y++) {
        for (int x = 0; x < count; x++) {
            vec2 at = (vec2(x, y) + 0.5) / float(count) - 0.5;
            vec4 texel = textureLod(Sampler1, uv + dx * at.x + dy * at.y, 0.0);
            sum += premultiplied ? texel : premultiply(texel);
        }
    }
    return sum / float(count * count);
}

// Square texels with edges exactly one screen pixel wide, at any scale.
vec4 samplePixelated(vec2 uv, vec2 dx, vec2 dy) {
    vec2 size = vec2(textureSize(Sampler1, 0));
    vec2 texel = uv * size;
    vec2 width = max(abs(dx * size) + abs(dy * size), 1e-5);
    vec2 seam = floor(texel + 0.5);
    vec2 snapped = seam + clamp((texel - seam) / width, -0.5, 0.5);
    return premultiply(textureLod(Sampler1, snapped / size, 0.0));
}

void main() {
    // Derivatives must be taken before any branch.
    vec2 dx = dFdx(vCoord);
    vec2 dy = dFdy(vCoord);
    int mode = int(vParams.x + 0.5);
    vec4 color = vColor;

    if (mode == SHAPE) {
        float pixel = max(length(vec2(dx.x, dy.x)), 1e-4);
        float d = roundBox(vCoord, vBox.xy, vParams.z);
        float coverage = clamp(0.5 - d / pixel, 0.0, 1.0);
        if (vParams.w > 0.0) {
            coverage -= clamp(0.5 - (d + vParams.w) / pixel, 0.0, 1.0);
        }
        color *= coverage;
    } else if (mode == SHADOW) {
        float outside = clamp(0.5 + roundBox(vCoord + vBox.zw, vBox.xy, vParams.z), 0.0, 1.0);
        color *= blurredBox(vCoord, vBox.xy, vParams.z, max(vParams.w, 0.25)) * outside;
    } else if (mode == GLYPH) {
        color *= textureLod(Sampler0, vCoord, 0.0).r;
    } else if (mode == IMAGE_AS_GLYPH) {
        color *= textureLod(Sampler1, vCoord, 0.0).r;
    } else if (mode == IMAGE_PIXELATED) {
        color *= samplePixelated(vCoord, dx, dy);
    } else {
        color *= sampleImage(vCoord, dx, dy, mode == IMAGE_PREMULTIPLIED);
    }

    color *= clamp(0.5 - roundBox(vPixel - vClip.xy, vClip.zw, vParams.y), 0.0, 1.0);
    if (color.a <= 0.0) {
        discard;
    }
    fragColor = color * ColorModulator;
}
