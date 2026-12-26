#version 150

// A picture of the world drawn anew: a few tones, dots between them, and ink where a thing ends. The alpha of the
// picture says where that is; pictures that do not say it get lines where their colours change.
uniform sampler2D Sampler0;
uniform vec2 Size;
uniform float Style; // 0 night, 1 ink, 2 noir, 3 paper, 4 plain
uniform float Drawn;
uniform float Filled;
uniform float Shown;

in vec2 uv;
in vec2 local;

out vec4 fragColor;

vec4 dot4(vec2 at) {
    return texture(Sampler0, (clamp(at, vec2(0.0), Size - 1.0) + 0.5) / Size);
}

float lum(vec3 c) {
    return dot(c, vec3(0.3, 0.59, 0.11));
}

float bayer(vec2 at) {
    int x = int(mod(at.x, 4.0)), y = int(mod(at.y, 4.0));
    int m[16] = int[16](0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5);
    return (float(m[y * 4 + x]) + 0.5) / 16.0;
}

float some(vec2 at) {
    return fract(sin(dot(at, vec2(12.9898, 78.233))) * 43758.5453);
}

vec3 ramp(float t, vec3 a, vec3 b, vec3 c, vec3 d, vec3 e) {
    return t < 1.0 ? a : t < 2.0 ? b : t < 3.0 ? c : t < 4.0 ? d : e;
}

// which of so many tones, with dots between two of them
float tone(float v, float many, float dither, float much) {
    return floor(clamp(v, 0.0, 0.999) * many + (dither - 0.5) * much);
}

void main() {
    vec2 at = floor(uv * Size);
    vec4 p = dot4(at);
    vec3 c = p.rgb;
    float l = lum(c), b = bayer(at);

    float ink = 1.0 - p.a;
    vec3 r = dot4(at + vec2(1.0, 0.0)).rgb, u = dot4(at + vec2(0.0, 1.0)).rgb;
    float edge = max(length(r - c), length(u - c));
    ink = max(ink, smoothstep(0.30, 0.50, edge) * 0.75);

    vec3 page, line, fresh, fill;
    if (Style < 0.5) {
        page = vec3(0.027, 0.047, 0.110);
        line = vec3(0.016, 0.027, 0.070);
        fresh = vec3(0.50, 0.76, 1.0);
        float t = tone(pow(l, 0.72), 5.0, b, 0.55);
        fill = ramp(t, vec3(0.035, 0.066, 0.155), vec3(0.075, 0.155, 0.330), vec3(0.165, 0.350, 0.620), vec3(0.480, 0.720, 0.920), vec3(0.910, 0.965, 1.0));
        float warm = c.r - max(c.b, c.g * 0.75);
        vec3 fire = ramp(t, vec3(0.150, 0.060, 0.090), vec3(0.420, 0.150, 0.120), vec3(0.800, 0.390, 0.150), vec3(0.990, 0.700, 0.300), vec3(1.0, 0.930, 0.700));
        if (warm * 2.6 > 0.35 + (b - 0.5) * 0.3) fill = fire;
    } else if (Style < 1.5) {
        page = vec3(0.955, 0.935, 0.880);
        line = vec3(0.075, 0.055, 0.110);
        fresh = line;
        float top = max(c.r, max(c.g, c.b)) + 0.001;
        float t = (tone(pow(top, 0.85), 5.0, b, 0.45) + 1.0) / 5.0;
        vec3 hue = c / top;
        hue = clamp(mix(vec3(lum(hue)), hue, 1.45), 0.0, 1.0);
        fill = mix(vec3(0.10, 0.07, 0.20), hue, t) * (0.35 + 0.65 * t);
    } else if (Style < 2.5) {
        page = vec3(0.93);
        line = vec3(0.02);
        fresh = line;
        float t = tone(pow(l, 0.9), 4.0, b, 0.7);
        fill = t < 1.0 ? vec3(0.03) : t < 2.0 ? vec3(b > 0.5 ? 0.62 : 0.05) : t < 3.0 ? vec3(b > 0.22 ? 0.93 : 0.40) : vec3(0.97);
        if (c.r - max(c.g, c.b) > 0.20) fill = c.r > 0.45 ? vec3(0.80, 0.10, 0.13) : vec3(0.42, 0.04, 0.08);
    } else if (Style < 3.5) {
        page = vec3(0.890, 0.810, 0.640);
        line = vec3(0.240, 0.140, 0.080);
        fresh = line;
        float t = tone(pow(l, 0.8), 5.0, b, 0.6);
        fill = ramp(t, vec3(0.330, 0.205, 0.125), vec3(0.520, 0.360, 0.220), vec3(0.700, 0.540, 0.350), vec3(0.840, 0.720, 0.520), vec3(0.930, 0.860, 0.700));
        fill = mix(fill, fill * (0.6 + 0.8 * c), 0.35);
    } else {
        page = vec3(0.03);
        line = fresh = c;
        fill = c;
        ink = 0.0;
    }

    float way = local.x * 0.62 + local.y * 0.38 + (some(floor(at / 3.0)) - 0.5) * 0.12;
    float drawn = step(way * 0.9 + 0.06, Drawn), filled = step(way * 0.9 + 0.06, Filled);
    float young = smoothstep(0.35, 0.0, Filled * 1.1 - way);
    vec3 made = mix(page, fill, filled);
    made = mix(made, mix(line, fresh, max(1.0 - filled, young * filled * 0.6)), clamp(ink, 0.0, 1.0) * drawn);
    fragColor = vec4(made, Shown);
}
