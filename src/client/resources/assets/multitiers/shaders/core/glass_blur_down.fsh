#version 330

// Dual Kawase blur, shrinking step: the target is half the size of the source.
uniform sampler2D Sampler0;

in vec2 uv;
out vec4 fragColor;

void main() {
    vec2 s = 1.0 / vec2(textureSize(Sampler0, 0));
    vec3 sum = texture(Sampler0, uv).rgb * 4.0;
    sum += texture(Sampler0, uv + vec2(-s.x, -s.y)).rgb;
    sum += texture(Sampler0, uv + vec2(s.x, -s.y)).rgb;
    sum += texture(Sampler0, uv + vec2(-s.x, s.y)).rgb;
    sum += texture(Sampler0, uv + vec2(s.x, s.y)).rgb;
    fragColor = vec4(sum / 8.0, 1.0);
}
