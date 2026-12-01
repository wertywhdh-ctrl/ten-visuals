#version 150

// Ten Visuals - rounded rectangle / soft glow vertex stage (Minecraft 1.21.4).
//
// The vertex stream is POSITION_COLOR, so the only attributes are the position and
// the per-vertex color. Both corner radii and the glow falloff are evaluated in the
// fragment stage from the rectangle-relative coordinates passed through here.

in vec3 Position;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

// Rectangle dimensions in GUI space (set from RenderSystem uniforms by the caller).
uniform vec2 RectSize;

out vec4 vertexColor;
out vec2 rectCoord;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    vertexColor = Color;

    // Normalized position inside the rectangle. Position is already in GUI space,
    // so it can be compared against RectSize directly.
    rectCoord = Position.xy / max(RectSize, vec2(1.0));
}
