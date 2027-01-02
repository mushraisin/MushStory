#version 150

// A ray of light between two places (D282): light gathered along the look through dusty air, and what it throws on the
// ground where it strikes. Laid over the finished picture like a shield.

#moj_import <mce:tone.glsl>

uniform sampler2D Depth;
uniform mat4 Back;
uniform vec3 From;      // both ends from the eye
uniform vec3 Foot;
uniform float Half;     // half of its width
uniform vec3 Tint;
uniform float Come;     // so far it has got, 0 to 1
uniform float Much;     // how strong it is
uniform float Since;    // seconds since it struck, below zero before
uniform float Clock;

in vec3 way;
out vec4 fragColor;

const float DOT = 8.0;
const int STEPS = 28;

float chance(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise(vec2 at) {
    return fract(52.9829189 * fract(dot(at, vec2(0.06711056, 0.00583715))));
}

// what it throws on what stands near its foot: rings that run away, a wheel of strokes, a glow
float ground(vec3 p, float w) {
    vec3 q = floor(p * DOT + 0.01) / DOT + 0.5 / DOT;
    float r = length(q.xz), turn = atan(q.z, q.x), high = exp(-max(abs(p.y) - 0.4, 0.0) * 0.9);
    float glow = 0.75 * exp(-r / (w * 1.5 + 0.4)), rings = 0.0;
    for (int i = 0; i < 3; i++) {
        float f = fract(Since * 0.55 + float(i) / 3.0), at = w + f * (w * 2.2 + 3.0);
        if (Since * 0.55 + float(i) / 3.0 < 1.0 && i > 0) continue;
        rings += step(abs(r - at), 0.14) * (1.0 - f) * 0.5;
    }
    float wheel = step(abs(r - w * 1.35 - 0.25), 0.07) * 0.5;
    wheel += step(abs(r - w * 1.35 - 0.62), 0.2) * step(0.62, fract((turn + Clock * 0.25) * 12.0 / 6.28318)) * 0.38;
    wheel += step(abs(r - w * 1.35 - 1.0), 0.07) * 0.35;
    float first = Since < 1.2 ? 0.9 * exp(-pow((r - Since * 16.0) / 1.1, 2.0)) * (1.0 - Since / 1.2) : 0.0;
    return (glow + rings + wheel * smoothstep(0.1, 0.7, Since) + first) * high;
}

void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    float depth = texelFetch(Depth, at, 0).r;
    vec4 e = Back * vec4(0.0, 0.0, 1.0, 0.0);
    vec3 eye = e.xyz / e.w;
    vec2 uv = (vec2(at) + 0.5) / vec2(textureSize(Depth, 0));
    vec4 q = Back * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    vec3 stands = q.xyz / q.w, d = normalize(way - eye), axis = normalize(Foot - From);
    float far = depth >= 1.0 ? 1e6 : length(stands - eye), all = length(Foot - From), head = all * Come;
    float flash = Since >= 0.0 ? 1.0 + 0.7 * exp(-Since * 3.5) : 1.0;
    float w = max(0.06, Half * mix(0.35, 1.0, Much) * mix(0.45, 1.0, smoothstep(0.85, 1.0, Come)) * flash);

    // where the look goes through it
    float wide = w * 2.6 + 0.5;
    vec3 o = eye - From, dp = d - axis * dot(d, axis), op = o - axis * dot(o, axis);
    float a = max(dot(dp, dp), 1e-6), b = dot(dp, op), c = dot(op, op) - wide * wide, in_ = b * b - a * c;
    float sum = 0.0, heart = 0.0;
    if (in_ > 0.0) {
        float s = sqrt(in_), t0 = max((-b - s) / a, 0.0), t1 = min((-b + s) / a, far);
        // not farther along than it has come
        float along = dot(d, axis), start = dot(o, axis);
        if (abs(along) > 1e-4) {
            float u0 = -start / along, u1 = (head - start) / along;
            t0 = max(t0, min(u0, u1));
            t1 = min(t1, max(u0, u1));
        }
        if (t1 > t0) {
            float each = (t1 - t0) / float(STEPS), off = noise(vec2(at));
            vec3 side = normalize(abs(axis.y) > 0.9 ? cross(axis, vec3(1.0, 0.0, 0.0)) : cross(axis, vec3(0.0, 1.0, 0.0))), other = cross(axis, side);
            for (int i = 0; i < STEPS; i++) {
                vec3 p = o + d * (t0 + (float(i) + off) * each);
                float l = dot(p, axis);
                vec2 flat_ = vec2(dot(p, side), dot(p, other));
                float r = length(flat_) / w;
                float size = max(0.25, w * 0.22);
                vec2 thread = floor(flat_ / size);
                float own = chance(vec3(thread, 1.0)), run = chance(vec3(thread, floor(l * 0.22 / size * 0.25 - Clock * (2.0 + 4.0 * own))));
                float body = smoothstep(1.06, 0.82, r) * (0.55 + 0.9 * run * run);
                float inner = smoothstep(0.55, 0.15, r);
                float halo = exp(-max(r - 0.8, 0.0) * 2.6) * 0.14;
                float end = 1.0 + 1.4 * exp(-(head - l) / (w + 0.6));
                sum += (body + inner * 0.8 + halo) * end * each;
                heart += inner * end * each;
            }
            sum /= w;
            heart /= w;
        }
    }
    float in_it = 1.0 - smoothstep(0.7, 1.7, length(op) / w); // whoever stands in it still sees something
    sum *= 1.0 - 0.72 * in_it;
    heart *= 1.0 - 0.8 * in_it;
    float thick = (1.0 - exp(-sum * 0.85)) * Much, core = (1.0 - exp(-heart * 1.1)) * Much;
    vec3 deep = Tint * mix(0.8, 1.0, thick), pale = mix(Tint, vec3(1.0), 0.62);
    vec4 out_ = vec4(mix(deep, pale, core * 0.85), 1.0) * thick * 0.92;
    if (depth < 1.0 && Since >= 0.0) {
        float g = clamp(ground(stands - Foot, w) * Much, 0.0, 0.8);
        out_ += vec4(mix(Tint, pale, g * 0.5), 1.0) * g * (1.0 - out_.a);
    }
    if (out_.a < 0.004) discard;
    fragColor = vec4(stored(held(out_.rgb / out_.a)) * out_.a, out_.a);
}
