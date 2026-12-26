#version 150

// Letters of metal in the dark and one light behind them: what it does not reach through them stays in shadow.
uniform sampler2D Sampler0;
uniform vec2 Size;     // of the window, in its own dots
uniform vec4 Letters;  // left, top, and how many dots of the font wide and high
uniform float Dot;     // how large a dot of the font is
uniform vec4 Light;    // where, how bright, how wide
uniform vec3 Tint;
uniform float Shown;

in vec2 texCoord0;
out vec4 fragColor;

const int STEPS = 64;

float ink(vec2 p) {
    vec2 at = floor((p - Letters.xy) / Dot);
    if (at.x < 0.0 || at.y < 0.0 || at.x >= Letters.z || at.y >= Letters.w) return 0.0;
    return step(0.5, texelFetch(Sampler0, ivec2(at), 0).a);
}

// 2 inside, 1 along the edge
float high(vec2 p) {
    float a = ink(p);
    if (a < 0.5) return 0.0;
    return 1.0 + ink(p + vec2(1.0, 0.0)) * ink(p - vec2(1.0, 0.0)) * ink(p + vec2(0.0, 1.0)) * ink(p - vec2(0.0, 1.0));
}

float noise(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    vec2 p = floor(texCoord0 * Size) + 0.5;
    vec3 hot = mix(Tint, vec3(1.0), 0.82);
    vec3 color;
    if (ink(p) > 0.5) {
        vec2 slope = vec2(high(p + vec2(1.0, 0.0)) - high(p - vec2(1.0, 0.0)), high(p + vec2(0.0, 1.0)) - high(p - vec2(0.0, 1.0))) * 0.5;
        float far = length(p - Light.xy);
        float near = Light.z / (1.0 + pow(far / (150.0 * Light.w), 2.0));
        vec3 to = normalize(vec3(Light.xy - p, 34.0));
        float lit = max(0.0, (dot(-slope, to.xy) + 0.9 * to.z) / sqrt(dot(slope, slope) + 0.8));
        float down = (p.y - Letters.y) / (Letters.w * Dot) - 0.4;
        float v = 0.08 + 1.15 * lit * near + 0.1 * near - 0.1 * down;
        v = clamp(floor(v * 8.0) / 8.0 + 0.04, 0.0, 1.0);
        vec3 dark = Tint * vec3(0.15, 0.14, 0.17), mid = mix(Tint, vec3(0.6), 0.35) * 0.82;
        color = v < 0.5 ? mix(dark, mid, v * 2.0) : mix(mid, vec3(0.97, 0.985, 1.0), v * 2.0 - 1.0);
    } else {
        vec2 q = floor(p / 2.0) * 2.0 + 1.0, way = Light.xy - q;
        float free = 0.0, start = noise(q) * 0.9;
        for (int i = 0; i < STEPS; i++) free += 1.0 - ink(q + way * (float(i) + start) / float(STEPS) * 0.96);
        free = min(1.0, free / float(STEPS) * 1.04);
        float far = length(way * vec2(1.0, 1.3));
        float glow = 0.42 / (1.0 + pow(far / 46.0, 2.0)) + 0.34 * exp(-pow(far / (190.0 * Light.w), 2.0));
        float v = glow * pow(free, 3.2) * Light.z;
        color = vec3(0.008, 0.013, 0.032) + v * mix(Tint, hot, clamp(v * 1.6 - 0.35, 0.0, 1.0));
        color += (noise(q + 7.0) - 0.5) * 0.006;
    }
    fragColor = vec4(pow(max(color, 0.0), vec3(0.85)), Shown);
}
