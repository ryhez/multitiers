#version 330

uniform sampler2D Sampler0; // sharp copy of the frame
uniform sampler2D Sampler1; // blurred copy

in vec2 local;
flat in vec4 tint;
flat in vec2 halfSize;
flat in float radius;
flat in float shadow;
flat in vec3 style;

out vec4 fragColor;

float roundedBox(vec2 p) {
    vec2 q = abs(p) - halfSize + radius;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

// Direction from the inside towards the nearest edge.
vec2 outward(vec2 p) {
    vec2 q = abs(p) - halfSize + radius;
    vec2 n = max(q.x, q.y) > 0.0 ? normalize(max(q, 0.0) + 1e-5) : (q.x > q.y ? vec2(1.0, 0.0) : vec2(0.0, 1.0));
    return n * vec2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
}

void main() {
    float pixel = max(length(dFdx(local)), 1e-4); // GUI pixels per screen pixel
    float d = roundedBox(local);
    float cover = clamp(0.5 - d / pixel, 0.0, 1.0);

    float shade = 0.0;
    if (shadow > 0.0) {
        float away = roundedBox(local - vec2(0.0, shadow * 0.25));
        float falloff = 1.0 - smoothstep(-shadow * 0.5, shadow * 1.2, away);
        shade = 0.34 * falloff * falloff;
    }
    if (cover <= 0.0 && shade <= 0.0) discard;

    vec2 n = outward(local);
    float line = max(pixel, 0.75);
    float edge = 1.0 - smoothstep(line * 0.5, line * 1.5, -d);

    vec3 color;
    float alpha;
    if (style.x < -0.001) {
        // Calm translucent fill: nothing is sampled.
        float rim = edge * style.z;
        alpha = tint.a + rim * (1.0 - tint.a);
        color = mix(tint.rgb * tint.a, vec3(1.0), rim) / max(alpha, 1e-4);
    } else {
        // A round bevel along the edge bends the view inwards; the middle is flat.
        float bevel = clamp(min(min(halfSize.x, halfSize.y), 6.0 + radius * 0.5), 1.0, 16.0);
        float t = clamp(1.0 + d / bevel, 0.0, 1.0);
        float bend = (1.0 - sqrt(1.0 - t * t)) * bevel * 1.6 * style.y;
        vec2 offset = -n * bend / pixel;
        vec2 uv = (gl_FragCoord.xy + vec2(offset.x, -offset.y)) / vec2(textureSize(Sampler0, 0));

        vec3 sharp = texture(Sampler0, uv).rgb;
        vec3 soft = texture(Sampler1, uv).rgb;
        color = mix(sharp, soft, style.x);
        color = mix(color, tint.rgb, tint.a);

        // Light from the top left: bright there and, weaker, on the opposite edge.
        float facing = dot(n, normalize(vec2(-0.6, -1.0)));
        float light = 0.22 + 0.78 * (facing > 0.0 ? facing * facing : 0.6 * facing * facing);
        color += style.z * (edge * light * 0.62 + pow(t, 5.0) * light * 0.10);
        alpha = 1.0;
    }

    float top = cover * alpha;
    float total = top + shade * (1.0 - cover);
    fragColor = vec4(color * top / max(total, 1e-4), total);
}
