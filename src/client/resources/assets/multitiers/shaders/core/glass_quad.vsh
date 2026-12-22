#version 330

// glass.vsh for 1.21-1.21.5, where the glass is drawn without the game's vertex buffers.
uniform vec2 Screen;   // GUI size of the window
uniform vec2 Center;
uniform vec2 HalfSize;
uniform vec2 Scale;
uniform float Margin;
uniform vec4 Tint;
uniform vec2 Shape;    // corner radius, shadow size
uniform vec3 Style;    // frost, refraction, rim

out vec2 local;
flat out vec4 tint;
flat out vec2 halfSize;
flat out float radius;
flat out float shadow;
flat out vec3 style;

void main() {
    vec2 corner = vec2(gl_VertexID & 1, gl_VertexID >> 1) * 2.0 - 1.0;
    local = corner * (HalfSize + Margin);
    vec2 position = (Center + local * Scale) / Screen;
    gl_Position = vec4(position.x * 2.0 - 1.0, 1.0 - position.y * 2.0, 0.0, 1.0);
    tint = Tint;
    halfSize = HalfSize;
    radius = Shape.x;
    shadow = Shape.y;
    style = Style;
}
