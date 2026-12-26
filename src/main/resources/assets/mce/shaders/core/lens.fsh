#version 150

// What is seen through a thing before the eyes (D115): the finished picture of the world is laid anew.
// Shows: 0 dark places, 1 a pale world with its spirits, 2 whoever lives, through walls too.

uniform sampler2D Picture;
uniform sampler2D Depth;
uniform sampler2D Beings;        // those the thing is about
uniform sampler2D BeingsDepth;
uniform mat4 Back;
uniform float Shows;
uniform vec3 Tint;
uniform float Reach;
uniform float Clock;
uniform float Power;             // 0 nothing left, 1 as it should be
uniform float Near;              // 0 to 1: one of the hidden is near
uniform float Ring;              // how far the wave has come, in blocks
uniform float Dot;               // a dot of the picture in pixels
uniform float Wide;

in vec2 place;

out vec4 fragColor;

ivec2 most;

float rough(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

vec3 point(vec2 at, float depth) {
    vec4 p = Back * vec4(at, depth * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

float grey(vec3 c) {
    return dot(c, vec3(0.32, 0.5, 0.18));
}

vec2 on(ivec2 pixel) {
    return (vec2(pixel) + 0.5) / vec2(most + 1) * 2.0 - 1.0;
}

ivec2 inside(vec2 pixel) {
    return clamp(ivec2(pixel), ivec2(0), most);
}

// how much of somebody is around a pixel, 0 to 1; what is cold shines blue only
vec2 body(ivec2 pixel, float far, bool walls) {
    float all = 0.0, any_ = 0.0, warm = 0.0;
    for (int y = -2; y <= 2; y++)
        for (int x = -2; x <= 2; x++) {
            ivec2 p = inside(vec2(pixel) + vec2(x, y) * far * 1.5);
            float w = exp(-0.36 * float(x * x + y * y));
            float d = texelFetch(BeingsDepth, p, 0).r;
            all += w;
            if (d >= 1.0 || walls && d > texelFetch(Depth, p, 0).r + 2e-5) continue;
            vec3 c = texelFetch(Beings, p, 0).rgb;
            any_ += w;
            warm += c.r + 1e-3 >= c.b * 0.5 ? w : 0.0;
        }
    return vec2(any_ / all, any_ > 0.0 ? warm / any_ : 0.0);
}

vec3 night(ivec2 pixel, float depth, float far, vec3 c, float grain) {
    float lamp = depth >= 1.0 ? 0.0 : 1.0 - smoothstep(Reach * 0.2, Reach * 1.15, far);
    lamp *= 1.0 - 0.45 * smoothstep(0.35, 1.35, length(place * vec2(1.0, 1.0 / Wide)));
    lamp *= lamp;
    float v = pow(grey(c), 1.05) * (0.05 + 1.75 * lamp) + 0.02 * lamp + 0.012;
    v += (grain - 0.5) * (0.045 + 0.09 * (1.0 - lamp));
    v = clamp(v, 0.0, 1.0);
    // dark parts are deep in colour, light ones nearly white
    return mix(Tint * Tint * 0.9, mix(Tint, vec3(1.0), 0.55), v) * v * 1.15 + Tint * 0.012;
}

vec3 pale(ivec2 pixel, float depth, float far, vec3 c, float grain) {
    float v = grey(c), rim = length(place * vec2(1.0, 0.9));
    v = pow(v, 0.66) * (1.0 - smoothstep(Reach * 0.4, Reach * 1.4, depth >= 1.0 ? Reach : far) * 0.75);
    v = floor(v * 26.0 + grain) / 26.0;
    vec3 out_ = mix(vec3(0.02, 0.02, 0.045), Tint, v) * (0.55 + 0.9 * v);
    vec2 b = body(pixel, 3.0 * Dot, true);
    float aura = b.x * (0.75 + 0.25 * sin(Clock * 2.3 + place.y * 9.0));
    out_ += mix(Tint, vec3(0.75, 0.9, 1.0), 0.4) * aura * 0.42;
    if (texelFetch(BeingsDepth, pixel, 0).r <= depth + 2e-5 && texelFetch(BeingsDepth, pixel, 0).r < 1.0)
        out_ = mix(out_, vec3(0.85, 0.94, 1.0) * (0.12 + 1.15 * texelFetch(Beings, pixel, 0).b), 0.72);
    // the glass is old at its rim
    return out_ * (1.0 - 0.75 * smoothstep(0.55, 1.3, rim)) + (grain - 0.5) * 0.02;
}

vec3 living(ivec2 pixel, float depth, float far, vec3 c, float grain) {
    // edges of the place, as a wave makes them out
    float edge = 0.0;
    if (depth < 1.0) {
        vec3 here = point(on(pixel), depth);
        int s = int(max(1.0, Dot * 0.5));
        for (int i = 0; i < 2; i++) {
            ivec2 d = i == 0 ? ivec2(s, 0) : ivec2(0, s);
            ivec2 a = inside(vec2(pixel + d)), b = inside(vec2(pixel - d));
            vec3 p = point(on(a), texelFetch(Depth, a, 0).r), q = point(on(b), texelFetch(Depth, b, 0).r);
            edge = max(edge, length(p + q - 2.0 * here) / (0.02 + 0.012 * far));
        }
        edge = clamp(edge - 0.25, 0.0, 1.0);
    }
    float seen = 1.0 - smoothstep(Reach * 0.55, Reach * 1.1, far);
    float wave = depth >= 1.0 ? 0.0 : smoothstep(2.6, 0.0, Ring - far) * step(far, Ring) * (1.0 - Ring / (Reach * 1.2));
    vec3 cold = vec3(0.10, 0.34, 0.36), deep = vec3(0.012, 0.03, 0.045);
    vec3 out_ = deep + cold * (0.4 * pow(grey(c), 0.7) + 1.1 * edge * seen) + vec3(0.12, 0.62, 0.6) * wave * (0.22 + 0.9 * edge);
    vec2 b = body(pixel, 2.0 * Dot, false), wide = body(pixel, 5.0 * Dot, false);
    float heat = clamp(b.x * 0.75 + wide.x * 0.35, 0.0, 1.0);
    heat = floor(heat * 9.0 + 0.5 * grain) / 9.0;
    vec3 warm = heat < 0.45 ? mix(vec3(0.2, 0.03, 0.12), Tint * vec3(0.9, 0.45, 0.4), heat / 0.45)
                            : mix(Tint * vec3(0.9, 0.45, 0.4) , mix(Tint, vec3(1.0, 0.97, 0.8), 0.7), (heat - 0.45) / 0.55);
    vec3 chill = mix(vec3(0.02, 0.06, 0.2), vec3(0.55, 0.85, 1.0), heat);
    out_ = mix(out_, mix(chill, warm, step(0.7, wide.y)), smoothstep(0.03, 0.3, heat));
    return out_ + (grain - 0.5) * 0.03;
}

void main() {
    most = textureSize(Picture, 0) - 1;
    vec2 pixel = gl_FragCoord.xy;
    float tick = floor(Clock * 24.0), row = floor(pixel.y / (Dot * 2.0));
    // one who should not be there spoils the picture
    float band = rough(vec2(floor(row / 9.0), floor(Clock * 9.0)));
    float tear = Shows > 1.5 ? 0.0 : Near * step(1.0 - 0.3 * Near, band) * (rough(vec2(row, tick)) - 0.5);
    tear += (1.0 - Power) * step(0.9, band) * (rough(vec2(row, tick + 3.0)) - 0.5) * 0.6;
    pixel.x += tear * 60.0 * Dot;
    ivec2 p = inside(pixel);
    float depth = texelFetch(Depth, p, 0).r;
    float far = length(point(on(p), depth) - point(on(p), 0.0));
    vec3 c = texelFetch(Picture, p, 0).rgb;
    float grain = rough(floor(gl_FragCoord.xy / Dot) + tick * vec2(7.31, 3.17));
    vec3 o = Shows < 0.5 ? night(p, depth, far, c, grain) : Shows < 1.5 ? pale(p, depth, far, c, grain) : living(p, depth, far, c, grain);
    if (Shows < 0.5 || Shows > 1.5) o *= 0.9 + 0.1 * step(1.0, mod(floor(gl_FragCoord.y / Dot), 3.0)); // rows of the screen
    if (Shows < 1.5) o += Tint * Near * step(0.985 - 0.02 * Near, rough(vec2(row, tick + 9.0))) * 0.25;
    fragColor = vec4(max(o, 0.0) * Power, 1.0);
}
