#version 150

// A shield of light over a place (D282): cells as in a comb, drawn in dots like all else. It is laid over the finished
// picture; from its depth it is known what stands before it and where it meets the ground.

#moj_import <mce:tone.glsl>

uniform sampler2D Depth;
uniform mat4 Back;
uniform vec3 Core;      // its middle from the eye
uniform float Radius;
uniform vec3 Tint;
uniform float Come;     // so much of it has risen, 0 to 1
uniform float Burst;    // it breaks: 0 to 1, less than 0 when it does not
uniform float Left;     // what is left of its strength, 0 to 1
uniform float Clock;
uniform float Cells;
uniform mat4 HitsA;     // where it was struck: the way from the middle, and how long ago; below zero there is none
uniform mat4 HitsB;

in vec3 way;
out vec4 fragColor;

const float PI = 3.14159265, PHI = 1.61803399, DOT = 8.0;

float chance(float n) {
    return fract(sin(n * 12.9898) * 43758.5453);
}

float part(float a, float b) {
    return fract(fract(a * floor(b * 1024.0) / 1024.0) + a * (b - floor(b * 1024.0) / 1024.0));
}

// the cell a place lies in, and how far its edge is, in blocks; cells lie around like the seeds of a sunflower
vec2 cell(vec3 p) {
    float phi = atan(p.z, p.x), up = p.y;
    float k = max(2.0, floor(log(Cells * PI * sqrt(5.0) * max(1.0 - up * up, 1e-5)) / log(PHI * PHI)));
    float fk = pow(PHI, k) / sqrt(5.0);
    vec2 f = vec2(floor(fk + 0.5), floor(fk * PHI + 0.5));
    vec2 ka = 2.0 * f / Cells;
    vec2 kb = 2.0 * PI * (vec2(part(f.x + 1.0, PHI - 1.0), part(f.y + 1.0, PHI - 1.0)) - (PHI - 1.0));
    mat2 back = mat2(ka.y, -ka.x, kb.y, -kb.x) / (ka.y * kb.x - ka.x * kb.y);
    vec2 c = floor(back * vec2(phi, up - 1.0 + 1.0 / Cells));
    float one = 9.0, two = 9.0, who = 0.0;
    vec3 first = vec3(0.0), second = vec3(0.0);
    for (int i = 0; i < 16; i++) {
        float y = 1.0 - 1.0 / Cells - dot(ka, vec2(float(i % 4) - 1.0, float(i / 4) - 1.0) + c);
        y = clamp(y, -1.0, 1.0) * 2.0 - y;
        float n = floor(Cells * 0.5 - y * Cells * 0.5), a = 2.0 * PI * part(n, PHI - 1.0);
        float h = 1.0 - (2.0 * n + 1.0) / Cells, w = sqrt(max(1.0 - h * h, 0.0));
        vec3 q = vec3(cos(a) * w, h, sin(a) * w), to = q - p;
        float d = dot(to, to);
        if (d < one - 1e-9) { two = one; second = first; one = d; first = q; who = n; }
        else if (d < two && d > one + 1e-9) { two = d; second = q; }
    }
    return vec2(who, (two - one) / (2.0 * max(length(second - first), 1e-4)) * Radius);
}

// whole numbers go back, not nothing: Veil (it comes with Sable) cannot read a bare "return"
int struck(vec4 h, vec3 n, float line, inout float much, inout float hot) {
    if (h.w < 0.0) return 0;
    float hard = length(h.xyz) - 1.0, far = acos(clamp(dot(n, normalize(h.xyz)), -1.0, 1.0)) * Radius;
    float ring = exp(-pow((far - h.w * 8.0) / 0.7, 2.0)) * exp(-h.w * 2.0), spot = exp(-far * 0.8) * exp(-h.w * 3.2);
    much += hard * (ring * (0.35 + line) + spot * 0.9);
    hot += hard * spot;
    return 0;
}

// colour and how much of it
vec4 shell(vec3 p, vec3 look) {
    vec3 n = normalize(floor(p * DOT) / DOT + 0.5 / DOT), real = normalize(p);
    float high = real.y, top = mix(-0.35, 1.08, Come);
    if (high > top) return vec4(0.0);
    vec2 c = cell(n);
    float own = chance(c.x + 3.0), other = chance(c.x * 1.7 + 11.0), hurt = 1.0 - Left;
    if (Burst >= 0.0 && own < Burst * 1.15) return vec4(0.0);
    float line = 1.0 - smoothstep(0.07, 0.16, c.y), breath = 0.5 + 0.5 * sin(Clock * (0.5 + own) + other * 6.28);
    float rim = pow(1.0 - abs(dot(real, look)), 2.6);
    float much = 0.045 + 0.42 * rim + line * (0.20 + 0.16 * breath) + (own > 0.9 ? 0.13 * breath : 0.0);
    float band = fract(Clock * 0.11 - high * 0.5); // a soft wave goes down it again and again
    much += (0.05 + 0.35 * line) * smoothstep(0.86, 0.93, band) * smoothstep(1.0, 0.93, band);
    much += 0.75 * exp(-(top - high) * Radius * 1.1) * step(Come, 0.999); // its rising edge
    float hot = 0.0;
    for (int i = 0; i < 4; i++) {
        struck(HitsA[i], n, line, much, hot);
        struck(HitsB[i], n, line, much, hot);
    }
    float weak = step(other, hurt * 0.8); // the weaker it is, the more of its cells fail
    float fail = weak * step(0.45, chance(floor(Clock * 9.0) + c.x));
    much = mix(much, much * 0.35 + line * 0.5, fail * 0.8);
    if (Burst >= 0.0) much = much * (1.0 - Burst) + exp(-(own - Burst * 1.15) * 14.0) * 0.7;
    vec3 warm = mix(Tint, vec3(1.0, 0.42, 0.16), 0.75 * weak * line * hurt + (Burst >= 0.0 ? 0.25 : 0.0));
    vec3 pale = mix(warm, vec3(1.0), 0.45);
    return vec4(mix(warm * 0.85, pale, clamp(much * 0.9 + hot * 0.5 - 0.2, 0.0, 1.0)), clamp(much, 0.0, 0.86));
}

void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    float depth = texelFetch(Depth, at, 0).r;
    vec4 e = Back * vec4(0.0, 0.0, 1.0, 0.0);
    vec3 eye = e.xyz / e.w;
    vec2 uv = (vec2(at) + 0.5) / vec2(textureSize(Depth, 0));
    vec4 q = Back * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    vec3 stands = q.xyz / q.w;
    float far = depth >= 1.0 ? 1e6 : length(stands - eye);
    vec3 d = normalize(way - eye), core = Core - eye;
    float b = dot(d, core), c = dot(core, core) - Radius * Radius, in_ = b * b - c;
    vec4 sum = vec4(0.0); // what lies before, with its share
    if (in_ > 0.0) {
        float s = sqrt(in_);
        vec4 near = b - s > 0.05 && b - s < far ? shell(d * (b - s) - core, d) : vec4(0.0);
        vec4 back = b + s > 0.05 && b + s < far ? shell(d * (b + s) - core, d) : vec4(0.0);
        if (c > 0.0) back.a *= 0.55; // from outside the other side is a shade of it only
        sum = vec4(near.rgb * near.a, near.a);
        sum += vec4(back.rgb, 1.0) * back.a * (1.0 - sum.a);
    }
    if (depth < 1.0) { // where it touches the world it shines on it
        vec3 p = stands - Core;
        p = floor(p * DOT + 0.01) / DOT + 0.5 / DOT;
        float off = abs(length(p) - Radius), up = normalize(p).y;
        float a = exp(-off * 2.2) * 0.55 * step(up, mix(-0.35, 1.08, Come)) * (Burst >= 0.0 ? 1.0 - Burst : 1.0);
        sum += vec4(Tint, 1.0) * a * (1.0 - sum.a);
    }
    if (sum.a < 0.004) discard;
    fragColor = vec4(stored(held(sum.rgb / sum.a)) * sum.a, sum.a);
}
