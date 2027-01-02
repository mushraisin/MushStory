#version 150

// Sampler1: how high each cell is (red, green), how far it is from what is not known (blue), how open it is (alpha)
uniform sampler2D Sampler1;
uniform float Clock;
uniform float Cells;
uniform float Tall;
// where in the world the corner lies, in cells: mist and waves stay in place when another part of the land comes
uniform vec2 Shift;
uniform vec3 Middle;
uniform vec3 Eye;
uniform vec3 Sun;
uniform vec3 Day;
uniform vec3 Air;
uniform vec3 Moth;
uniform float Shine;

in vec3 place;
in vec4 color;
in vec3 normal;
in float warm;
in float up;

out vec4 fragColor;

vec4 cell(vec2 p) {
    if (p.x < 0.0 || p.y < 0.0 || p.x >= Cells || p.y >= Cells) return vec4(0.0, 0.0, 0.0, 1.0);
    return texelFetch(Sampler1, ivec2(p), 0);
}

float high(vec2 p) {
    vec4 c = cell(p);
    return (c.r * 255.0 * 256.0 + c.g * 255.0) / 65535.0 * 128.0;
}

vec2 around(vec2 p) { // the two last numbers, soft
    vec2 q = p - 0.5, i = floor(q), f = q - i;
    return mix(mix(cell(i).ba, cell(i + vec2(1, 0)).ba, f.x), mix(cell(i + vec2(0, 1)).ba, cell(i + vec2(1, 1)).ba, f.x), f.y);
}

// how much of a light comes here past hills and trees
float open(vec3 p, vec3 dir, float far) {
    float t = 0.35, res = 1.0;
    for (int i = 0; i < 56; i++) {
        vec3 q = p + dir * t;
        if (t > far || q.y > Tall) break;
        float over = q.y - high(q.xz);
        if (over < 0.0) return 0.0;
        res = min(res, 7.0 * over / t + 0.12);
        t += 0.42 + t * 0.035;
    }
    return clamp(res, 0.0, 1.0);
}

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = p - i;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float cloud(vec2 p) {
    vec2 w = vec2(Clock * 0.10, Clock * 0.04);
    p /= Cells / 128.0;
    float a = noise(p * 0.045 + w * 0.5) * 0.5 + noise(p * 0.11 - w) * 0.3 + noise(p * 0.26 + w * 1.6) * 0.2;
    return a;
}

// whole numbers go back, not nothing: Veil (it comes with Sable) cannot read a bare "return"
int paint() {
    float unit = Cells / 128.0;
    vec3 n = normalize(normal);
    vec3 to = Moth - place;
    float d = length(to);
    vec3 dir = to / max(d, 0.001);
    float near = d / (26.0 * unit);
    float glow = Shine / (1.0 + near * near * 3.0 + near * 0.6) * smoothstep(4.2, 1.6, near);

    // the mist over what is not known
    vec2 cp = floor(place.xz * 2.0) / 2.0 + 0.25 + Shift;
    float c = cloud(cp);
    float out1 = length((place - Middle).xz) / Middle.x;
    vec3 mist = mix(vec3(0.020, 0.030, 0.058), vec3(0.150, 0.205, 0.320), smoothstep(0.28, 0.80, c));
    mist *= 0.35 + 1.0 * exp(-pow(max(0.0, out1 - 0.55), 2.0) * 1.5);
    mist += vec3(0.16, 0.27, 0.50) * glow * (0.35 + 0.9 * smoothstep(0.3, 0.8, c));
    if (color.a < 0.3) {
        fragColor = vec4(mist, 1.0);
        return 0;
    }

    vec2 soft = around(place.xz + n.xz * 0.4);
    float shadeOn = smoothstep(0.7, 1.0, up);
    float seen = mix(1.0, soft.y, shadeOn);
    vec3 base = color.rgb;
    bool water = color.a < 0.99;
    float mine = high(place.xz);
    bool top = n.y > 0.5;

    // every step of the land has an edge: light where it falls, dark where the next one rises
    if (top && !water && shadeOn > 0.0 && abs(mine - place.y) < 0.3) {
        vec2 f = fract(place.xz);
        float px = max(fwidth(place.x) + fwidth(place.z), 0.001), rim = 0.0, dark = 0.0;
        vec4 by = vec4(f.x, 1.0 - f.x, f.y, 1.0 - f.y);
        vec4 h = vec4(high(place.xz - vec2(1, 0)), high(place.xz + vec2(1, 0)), high(place.xz - vec2(0, 1)), high(place.xz + vec2(0, 1))) - mine;
        for (int i = 0; i < 4; i++) {
            if (h[i] < -0.25) rim = max(rim, 1.0 - smoothstep(0.10, 0.10 + px, by[i]));
            dark = max(dark, clamp(h[i], 0.0, 1.2) * (1.0 - by[i]) * (1.0 - by[i]));
        }
        base *= (1.0 + 0.22 * rim * clamp(0.5 / px, 0.0, 1.0)) * (1.0 - 0.38 * dark * shadeOn);
    }

    vec3 from = place + n * 0.12;
    float sun = max(0.0, dot(n, Sun));
    if (sun > 0.0) sun *= mix(1.0, open(from, Sun, 200.0), shadeOn);
    float moth = 0.25 + 0.75 * max(0.0, dot(n, dir));
    if (glow > 0.01) moth *= mix(1.0, 0.10 + 0.90 * open(from, dir, d), shadeOn);

    // one looks at one place; all else is darker
    float r = length((place - Eye).xz) / (Cells * 0.62);
    float look = 0.30 + 0.80 * exp(-r * r);
    vec3 light = (Air * seen * seen + Day * sun) * look;
    light += vec3(0.72, 0.98, 1.45) * glow * moth * (0.5 + 0.5 * seen);
    light += vec3(0.95, 0.52, 0.22) * warm * (0.4 + 0.6 * seen);
    vec3 lit = base * light;
    lit = lit * 1.18 / (1.0 + 0.32 * lit);

    if (water && top) {
        vec2 q = floor(place.xz * 2.0) / 2.0 + Shift;
        float a = Clock * 1.1;
        vec2 wave = vec2(sin(q.x * 0.9 + q.y * 0.5 + a) + sin(q.y * 1.7 - a * 1.3), sin(q.y * 0.8 - q.x * 0.6 + a * 1.2) + sin(q.x * 1.5 + a)) * 0.03;
        vec3 wn = normalize(vec3(wave.x, 1.0, wave.y));
        vec3 eye = normalize(vec3(0.0, 0.8, 0.6));
        float s = pow(max(0.0, dot(wn, normalize(dir + eye))), 60.0), m = pow(max(0.0, dot(wn, normalize(Sun + eye))), 90.0);
        lit *= 1.0 + 0.8 * (wave.x + wave.y);
        lit += vec3(0.55, 0.80, 1.10) * s * glow * 1.6 + Day * m * sun * 0.15;
    }

    // the land ends in the mist
    float edge = soft.x * 10.0 + (noise(cp * 0.22 / unit + Clock * 0.05) - 0.5) * 7.0;
    float gone = 1.0 - smoothstep(2.0, 8.0, edge);
    gone = max(gone, 0.75 * smoothstep(5.0, 0.0, place.y - c * 5.0) * (1.0 - soft.x));
    gone = max(gone, (1.0 - up) * 0.8);
    fragColor = vec4(mix(lit, mist, clamp(gone, 0.0, 1.0)), 1.0);
    return 0;
}

void main() {
    paint();
}
