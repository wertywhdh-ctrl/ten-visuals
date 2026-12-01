#version 150

// Ten Visuals - rounded rectangle / soft glow fragment stage (Minecraft 1.21.4).
//
// Implements a signed-distance-field rounded box:
//   * Radius     - per-corner radii (top-left, top-right, bottom-right, bottom-left)
//   * Softness   - antialiasing width in pixels
//   * GlowStrength - when > 0 the shape is hollow and the field is used to emit an
//                    outward glow instead of a solid fill.
//
// The shader deliberately mirrors the uniform set declared in rounded_rect.json so
// the vanilla ShaderLoader can bind everything automatically.

in vec4 vertexColor;
in vec2 rectCoord;

uniform vec4 ColorModulator;
uniform vec4 Radius;
uniform vec2 RectSize;
uniform float Softness;
uniform float GlowStrength;

out vec4 fragColor;

// Signed distance to a rounded box centred on the origin, half extents b.
float roundedBoxSdf(vec2 p, vec2 b, vec4 r) {
    // Select the radius for the quadrant the point lies in.
    r.xy = (p.x > 0.0) ? r.xy : r.zw;
    r.x  = (p.y > 0.0) ? r.x  : r.y;
    vec2 q = abs(p) - b + r.x;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r.x;
}

void main() {
    // Work in pixel space so the radius and softness stay uniform on screen.
    vec2 halfSize = max(RectSize, vec2(1.0)) * 0.5;
    vec2 p = (rectCoord - 0.5) * max(RectSize, vec2(1.0));

    vec4 color = vertexColor;
    float alpha = 1.0;

    if (GlowStrength > 0.0) {
        // Glow: positive distance outside the box, fading with distance.
        float d = roundedBoxSdf(p, halfSize, Radius);
        float glow = exp(-max(d, 0.0) / max(Softness, 0.001));
        alpha = glow * GlowStrength;
    } else {
        // Solid rounded fill with analytic antialiasing.
        float d = roundedBoxSdf(p, halfSize, Radius);
        alpha = 1.0 - smoothstep(-Softness, Softness, d);
    }

    if (alpha <= 0.001) {
        discard;
    }

    color.a *= alpha;
    fragColor = color * ColorModulator;
}
