#version 330

// Dual Kawase blur, growing step: the target is twice the size of the source.
uniform sampler2D Sampler0;

in vec2 uv;
out vec4 fragColor;

void main() {
    vec2 h = 0.5 / vec2(textureSize(Sampler0, 0));
    vec3 sum = texture(Sampler0, uv + vec2(-h.x * 2.0, 0.0)).rgb;
    sum += texture(Sampler0, uv + vec2(h.x * 2.0, 0.0)).rgb;
    sum += texture(Sampler0, uv + vec2(0.0, -h.y * 2.0)).rgb;
    sum += texture(Sampler0, uv + vec2(0.0, h.y * 2.0)).rgb;
    sum += texture(Sampler0, uv + vec2(-h.x, h.y)).rgb * 2.0;
    sum += texture(Sampler0, uv + vec2(h.x, h.y)).rgb * 2.0;
    sum += texture(Sampler0, uv + vec2(h.x, -h.y)).rgb * 2.0;
    sum += texture(Sampler0, uv + vec2(-h.x, -h.y)).rgb * 2.0;
    fragColor = vec4(sum / 12.0, 1.0);
}
