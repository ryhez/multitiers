#version 330

// LineWidth, the last member before 1.21.11, is left out: it is not used and does not move the others.
layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};
layout(std140) uniform Projection {
    mat4 ProjMat;
};

in vec3 Position;
in vec4 Color;
in vec2 UV0;   // offset from the shape's centre, GUI pixels
in ivec2 UV1;  // half size * 8
in ivec2 UV2;  // corner radius * 8, shadow size
in vec3 Normal; // frost, refraction, rim

out vec2 local;
flat out vec4 tint;
flat out vec2 halfSize;
flat out float radius;
flat out float shadow;
flat out vec3 style;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    local = UV0;
    tint = Color * ColorModulator;
    halfSize = vec2(UV1) / 8.0;
    radius = float(UV2.x) / 8.0;
    shadow = float(UV2.y);
    style = Normal;
}
