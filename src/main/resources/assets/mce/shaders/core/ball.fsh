#version 150

// Another land in the sky (D186, D188): a ball of blocks, walked through block by block from the eye. The blocks lie along
// its ground: they are the squares of a cube blown up to a ball, so land, trees and houses stand upright everywhere.
// What stands on each square is worked out before, see LandBlocks; here a square is only looked up.
in vec3 way;

uniform sampler2D Land, Strip;
uniform vec3 Core, Sun, Air, Day, Dark, Tint;
uniform mat3 Turn;
uniform float Radius, Crack, Mist, Lights, Pixel, Veil, Fine, Rough, Tone;

out vec4 fragColor;

const int SKY = 21; // how high its clouds are
const int LOT = 10; // squares of a town
const int NONE = 0, GROUND = 1, LEAVES = 2, TRUNK = 3, WALL = 4, ROOF = 5, FRAME = 6, CHIMNEY = 7, POST = 8, LAMP = 9;
const float REACH = 11.0; // blocks around a square that are not higher than its Cap
const vec3 WARM = vec3(1.0, 0.66, 0.30);
float Wide; // blocks from the middle of a gap to its edge
vec3 Facing; // the way from the middle of the land to the eye

float h3(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float h2(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float n3(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(h3(i), h3(i + vec3(1, 0, 0)), f.x), mix(h3(i + vec3(0, 1, 0)), h3(i + vec3(1, 1, 0)), f.x), f.y),
        mix(mix(h3(i + vec3(0, 0, 1)), h3(i + vec3(1, 0, 1)), f.x), mix(h3(i + vec3(0, 1, 1)), h3(i + vec3(1, 1, 1)), f.x), f.y),
        f.z);
}

#moj_import <mce:land.glsl>

// --- the way of a ray through the blocks ---

int Y, Face; // the layer; through what it came in: 0 and 1 a side, 2 from above, 3 from below
vec2 Go;
vec4 Cloud;
float CloudAt;

int trace(vec3 o, vec3 d, inout float t, float end, int most, bool clouds) {
    float b = dot(o, d), q = b * b - dot(o, o);
    vec3 p = o + d * t, oa, da;
    side(p);
    C = ivec2(clamp(floor(on(p)), -N, N - 1.0));
    Y = int(floor(length(p) - Radius));
    Face = 2;
    vec2 tt;
    bool fresh = true, moved = true;
    for (int i = 0; i < most; i++) {
        if (fresh) {
            oa = vec3(dot(o, A), dot(o, B), dot(o, M));
            da = vec3(dot(d, A), dot(d, B), dot(d, M));
            Go = sign(da.xy * oa.z - oa.xy * da.z);
            fresh = false;
        }
        if (moved) {
            column();
            vec2 k = tan((vec2(C) + max(Go, 0.0)) / S);
            tt = (k * oa.z - oa.xy) / (da.xy - k * da.z);
            if (!(tt.x > t - 0.01)) tt.x = 1e9;
            if (!(tt.y > t - 0.01)) tt.y = 1e9;
            moved = false;
        }
        if (Y > Cap && !(clouds && Cloud.a == 0.0 && (Y == SKY || Y == SKY + 1))) { // empty air is left out
            float a = Radius + float(Cap + 1), e = q + a * a, to = t + REACH;
            if (t < -b && e > 0.0) to = min(to, -b - sqrt(e));
            if (clouds && Cloud.a == 0.0) {
                a = Radius + float(SKY) + (Y > SKY ? 2.0 : 0.0);
                e = q + a * a;
                if (e > 0.0) to = min(to, Y < SKY ? -b + sqrt(e) : t < -b ? -b - sqrt(e) : 1e9);
            }
            if (to > t + 1.5) {
                t = to + 0.001;
                if (t > end) return NONE;
                p = o + d * t;
                side(p);
                C = ivec2(clamp(floor(on(p)), -N, N - 1.0));
                Y = int(floor(length(p) - Radius));
                Face = 2;
                fresh = moved = true;
                continue;
            }
        }
        int w = block(Y);
        if (w != NONE && w < POST) return w;
        if (clouds && Clouded && Cloud.a == 0.0 && (Y == SKY || Y == SKY + 1)) {
            Cloud = vec4(Face == 2 ? 1.0 : Face == 3 ? 0.7 : Face == 0 ? 0.8 : 0.9);
            CloudAt = t;
        }
        if (t > end) return NONE;
        float r = Radius + float(Y), e = q + r * r;
        bool down = t < -b && e > 0.0, free = Y > Crown && !(clouds && (Y == SKY || Y == SKY + 1));
        float th = down ? -b - sqrt(e) : -b + sqrt(max(q + (r + 1.0) * (r + 1.0), 0.0));
        if (free) { // above all that stands here: down to it at once, or on to the next square
            r = Radius + float(Crown + 1);
            e = q + r * r;
            down = t < -b && e > 0.0;
            th = down ? -b - sqrt(e) : 1e9;
            if (clouds && down && Y > SKY + 1 && Crown < SKY + 1) th = min(th, -b - sqrt(q + (Radius + float(SKY) + 2.0) * (Radius + float(SKY) + 2.0)));
            if (clouds && !down && Y < SKY) th = -b + sqrt(q + (Radius + float(SKY)) * (Radius + float(SKY)));
        }
        if (w != NONE) { // a post and its lamp are thinner than a block
            float next = min(th, min(tt.x, tt.y));
            vec2 mid = vec2(C) + 0.5, a = on(o + d * t) - mid, ab = on(o + d * next) - mid - a;
            float near = clamp(-dot(a, ab) / max(dot(ab, ab), 1e-6), 0.0, 1.0);
            if (length(a + ab * near) < (w == POST ? 0.13 : 0.27)) {
                t = mix(t, next, near);
                return w;
            }
        }
        if (th <= tt.x && th <= tt.y) {
            t = max(t, th);
            Y = free ? int(floor(length(o + d * t) - Radius + (down ? -0.01 : 0.01))) : Y + (down ? -1 : 1);
            Face = down ? 2 : 3;
            continue;
        }
        int x = tt.x < tt.y ? 0 : 1;
        t = max(t, tt[x]);
        if (free) Y = max(Crown + 1, int(floor(length(o + d * t) - Radius)));
        C[x] += int(Go[x]);
        moved = true;
        Face = x;
        if (float(C[x]) >= N || float(C[x]) < -N) { // over the edge of the cube
            p = o + d * (t + 0.002);
            side(p);
            C = ivec2(clamp(floor(on(p)), -N, N - 1.0));
            fresh = true;
        }
    }
    return NONE;
}

// corners between blocks are darker
float corners(ivec2 c, int y, vec2 u) {
    int face = Face;
    ivec2 r = face == 0 ? ivec2(0, 1) : ivec2(1, 0), before = c;
    if (face < 2) before[face] -= int(Go[face]);
    vec2 at = u * 2.0 - 1.0;
    ivec2 near = ivec2(sign(at));
    float has[3];
    for (int k = 0; k < 3; k++) { // the two beside this quarter, then the one at its corner
        ivec2 o = k == 0 ? ivec2(near.x, 0) : k == 1 ? ivec2(0, near.y) : near;
        C = clamp(before + (face > 1 ? o : r * o.x), ivec2(-int(N)), ivec2(int(N) - 1));
        column();
        int w = block(face > 1 ? (face == 2 ? y + 1 : y - 1) : y + o.y);
        has[k] = float(w != NONE && w < POST);
    }
    vec2 e = smoothstep(0.0, 1.0, abs(at));
    return 1.0 - 0.36 * max(max(has[0] * e.x, has[1] * e.y), has[2] * e.x * e.y) - 0.14 * has[0] * has[1] * e.x * e.y;
}

// what hangs in a sky has something of its colour, the more the less bright it is (D195)
vec3 toned(vec3 c) {
    float g = dot(c, vec3(0.30, 0.59, 0.11));
    return mix(c, g * Tint, Tone * mix(0.62, 0.40, smoothstep(0.15, 0.75, g)));
}

vec3 pic(float i, vec2 u, float far) {
    return textureLod(Strip, vec2((i + clamp(u.x, 0.03, 0.97)) / 40.0, clamp(u.y, 0.02, 0.98)), clamp(log2(max(far * 16.0, 1.0)), 0.0, 4.0)).rgb;
}

// glass in a wall with its frame: lit in some houses when it is night there
vec3 window(vec2 u, float far, vec2 seed, float day, inout vec3 lamp) {
    vec2 w = abs(u - 0.5);
    float on = step(0.42, h2(seed + id() * 3.1)), pane = step(max(w.x, w.y), 0.36), bar = step(0.045, min(w.x, w.y));
    float near = 1.0 - smoothstep(0.25, 0.7, far);
    lamp = WARM * on * (1.0 - day) * Lights * 1.35 * mix(0.45, pane * mix(0.35, 1.0, bar) * (0.72 + 0.5 * (1.0 - u.y)), near);
    vec3 glass = mix(vec3(0.10, 0.14, 0.21), Air * 0.55, 0.35 * day * step(0.5, fract((u.x + u.y) * 1.5)));
    return mix(vec3(0.22, 0.16, 0.10), glass, mix(0.6, pane * bar, near));
}

vec3 built(int what, ivec2 lot, int y, vec2 u, float far, float day, inout vec3 lamp) {
    float a = h2(id() + 2.0), b = h2(id() + 7.0);
    float wall = Form == 3 ? (a < 0.4 ? 25.0 : a < 0.7 ? 24.0 : 22.0) : Form == 4 ? 24.0 : a < 0.38 ? 21.0 : a < 0.62 ? 23.0 : a < 0.82 ? 22.0 : 24.0;
    float roof = b < 0.45 ? 27.0 : b < 0.75 ? 28.0 : 29.0;
    if (Form == 7) return pic(what == ROOF ? 39.0 : what == FRAME ? 30.0 : 23.0, u, far);
    if (what == ROOF) return pic(roof, u, far) * (Face == 2 ? 1.0 : 0.86);
    if (what == FRAME) return pic(Form == 3 ? wall : 30.0, u, far) * (Form == 3 ? 0.82 : 1.0);
    if (what == CHIMNEY) return pic(22.0, u, far) * 0.8;
    if (what == POST) return vec3(0.13, 0.12, 0.13);
    if (what == LAMP) {
        lamp = WARM * Lights * (1.0 - 0.6 * day) * step(abs(u.y - 0.55), 0.3) * 1.5;
        return vec3(0.16, 0.14, 0.13);
    }
    vec3 c = pic(wall, u, far);
    if (Face > 1) return c;
    bool end = (Face == 0) != Across; // a wall under the gable
    int s = end ? lot.y : lot.x, floor_ = y % 3;
    if (y < High && Form < 3 && !end && s == 4 && y < 2 && Go[Face] > 0.0) { // the door
        vec2 w = abs(u - vec2(0.5, 0.5));
        return pic(30.0, u, far) * (w.x > 0.4 || (y == 1 && u.y < 0.12) ? 0.5 : 0.8);
    }
    bool glass = Form == 3 ? (a < 0.4 ? floor_ > 0 && s > 1 && s < 7 : floor_ == 1 && s % 2 == 0) && y < High : Form == 4 ? lot.x < 4 ? y == 7 && s % 2 == 0 : y == 2 && s % 2 == 0 : floor_ == 1 && s % 2 == 1 || y == High && s == 4;
    if (glass && (y <= High || Form == 4)) return window(u, far, vec2(s + Face * 9 + int(Go[Face]) * 30, y), day, lamp);
    return c;
}

vec3 ground(ivec2 lot, int deep, vec2 u, float far, float day) {
    bool bare = Kind == 3 || Kind == 8 || Kind == 10 || Kind >= 13;
    float i = float(Kind);
    if (Torn) return pic(Top == LAVA ? 31.0 : deep < 2 && h2(vec2(C)) < 0.4 ? 15.0 : Y < 0 ? 37.0 : Y < Kind ? 9.0 : 26.0, u, far);
    if (Form > 0 && Form < 7) {
        bool street = min(lot.x, lot.y) < 0;
        bare = street;
        i = street || (Form < 3 && lot.x == 4 && lot.y < 2) ? 14.0 : Form == 3 || Form == 4 ? 13.0 : Kind >= 13 ? 4.0 : i;
        if (Form == 5 && min(lot.x, lot.y) > 0 && max(lot.x, lot.y) < 7 && deep == 0 && Face == 2) {
            if (lot.x == 4) return pic(1.0, u, far);
            return mix(pic(26.0, u, far) * 0.72, pic(7.0, u, far) * vec3(1.15, 1.0, 0.55), step(0.42, abs(fract(u.y * 2.0) - 0.5) * 2.0));
        }
    }
    if (Face == 2 || i < 2.5 && deep < 3) return pic(i, u, far);
    if (Kind == 8 && deep > 0) { // coloured layers, the same all around a mountain
        int k = (Y + 40) % 7;
        return pic(k == 0 || k == 4 ? 34.0 : k == 2 ? 35.0 : k == 5 ? 36.0 : 33.0, u, far);
    }
    if (Y < 0) return pic(37.0, u, far);
    if (bare && deep < 3) return pic(i, u, far);
    if (deep == 0 && u.y < 0.22) return pic(i, u, far);
    return pic(i == 9.0 || deep > 2 ? 9.0 : 26.0, u, far);
}

vec4 ball(vec3 d) {
    N = max(10.0, floor(Radius * 0.0785398) * 10.0);
    S = N * 1.2732395;
    vec3 eye = Turn * -Core, look = Turn * d, sun = Turn * Sun;
    float rim = max(13.0 + 20.0 * Rough, Veil > 0.0 ? float(SKY) + 2.5 : 0.0);
    float b = dot(eye, look), cc = dot(eye, eye), outer = Radius + rim, inner = Radius - (Crack > 0.0 ? 9.0 : 0.5);
    Wide = (0.9 + 3.0 * Crack) * (0.5 + Radius / 256.0);
    Facing = normalize(eye);
    float q = b * b - cc + outer * outer;
    if (q < 0.0 || (b > 0.0 && cc > outer * outer)) return vec4(0.0);
    q = sqrt(q);
    float t = max(-b - q, 0.0) + 0.001, t1 = -b + q, q2 = b * b - cc + inner * inner;
    if (q2 > 0.0 && -b - sqrt(q2) > 0.0) t1 = -b - sqrt(q2) + 1.0;
    Cloud = vec4(0.0);
    vec4 veil = vec4(0.0);
    vec3 o = eye, r = look, n, f, a, lamp = vec3(0.0);
    float gap = 9.0, open = 1.0;
    bool torn = false;
    vec2 u;
    int what, up = 0, most = 700;
    float shade = 1.0, lit = 0.0, much = 0.0, far = 0.0, day = 0.0;
    for (int pass = 0; pass < 2; pass++) { // first what is seen, then what stands between it and the sun
        int w = trace(o, r, t, t1, most, pass == 0 && Veil > 0.0);
        if (pass == 1) {
            if (w != NONE) lit *= 1.0 - 0.62 * much;
            break;
        }
        what = w;
        if (Cloud.a > 0.0) {
            vec3 k = normalize(eye + look * CloudAt);
            veil = vec4(mix(Dark * 1.7, Day * 1.05, smoothstep(-0.12, 0.4, dot(k, sun))) * Cloud.r, 0.86 * Veil);
            // beside the land its clouds would be a dark streak in the sky
            veil.a *= 1.0 - smoothstep(Radius + 5.0, Radius + float(SKY) - 4.0, length(cross(eye, look)));
        }
        if (what == NONE) return vec4(toned(veil.rgb), veil.a);
        vec3 h = eye + look * t;
        n = normalize(h);
        vec2 g = on(h);
        u = fract(g);
        float alt = length(h) - Radius;
        far = t * Pixel;
        day = lit = smoothstep(-0.12, 0.35, dot(n, sun));
        f = Face == 2 ? n : Face == 3 ? -n : Face == 0 ? -Go.x * normalize(A * dot(M, n) - M * dot(A, n)) : -Go.y * normalize(B * dot(M, n) - M * dot(B, n));
        if (Face < 2) u = vec2(u[1 - Face], 1.0 - fract(alt));
        up = Y - Top;
        gap = Gap;
        torn = Torn;
        open = mix(1.0, Open, what == GROUND ? 0.55 : 0.3);
        if (what == GROUND) {
            a = ground(Lot, Top - 1 - Y, u, far, day) * (0.94 + 0.10 * h3(vec3(C, Y) + float(Side) * 50.0));
            if (Kind < 3) a += 0.25 * Day * pow(max(dot(reflect(look, n), sun), 0.0), 24.0) * day;
            vec2 post = vec2(Lot) + fract(g) - 0.5;
            if (Form > 0 && Form < 5) lamp = WARM * 0.4 * Lights * (1.0 - day) * exp(-0.22 * dot(post, post));
        } else if (what == LEAVES) a = pic(Kind == 3 || Kind == 8 ? 32.0 : Kind == 10 || Kind == 11 ? 38.0 : Kind == 6 ? 17.0 : Kind == 12 ? 18.0 : 16.0, u, far) * (0.80 + 0.3 * h2(id()));
        else if (what == TRUNK) a = pic(Kind == 12 ? 20.0 : 19.0, u, far);
        else a = built(what, Lot, up, u, far, day, lamp);

        // sides turned to the sun are bright, the others are not black
        float turned = dot(f, sun);
        shade = Face == 2 ? 1.0 : Face == 3 ? 0.5 : 0.62 + 0.26 * clamp(turned + 0.2, 0.0, 1.0);
        if (far >= 0.6) break;
        much = 1.0 - smoothstep(0.3, 0.6, far);
        shade *= mix(1.0, corners(C, Y, Face < 2 ? vec2(u.x, 1.0 - u.y) : u), much);
        if (day < 0.05 || turned <= 0.0) break;
        o = h + f * 0.03;
        r = sun;
        t = 0.0;
        t1 = 22.0;
        most = 26;
    }
    vec3 col = toned(a * mix(Dark, Day, lit) * shade * open);
    if (Crack > 0.0) {
        // fire down in the gaps lights their walls and the edges; a house beside one has burnt already
        bool fire = torn && up < 0 && Y < LAVA;
        if (what > GROUND && gap < 2.5) { col = a * 0.16; lamp = vec3(0.0); }
        if (fire) col = a * vec3(1.75, 1.6, 1.2) + vec3(0.10, 0.05, 0.0);
        else if (torn) lamp += vec3(1.0, 0.36, 0.08) * (0.9 * exp(-0.55 * float(Y - LAVA)) + 0.10);
        else lamp += vec3(1.0, 0.34, 0.07) * exp(-0.9 * gap) * (Face == 2 ? 0.16 : 0.34) * (what < WALL ? 1.0 : exp(-0.3 * float(up)));
    }
    col += lamp;
    float edge = pow(1.0 - max(dot(n, -look), 0.0), 3.0);
    col = mix(col, Air, clamp(edge * (0.18 + 0.6 * day), 0.0, 0.85));
    return vec4(mix(col, toned(veil.rgb), veil.a), 1.0);
}

// colour already multiplied, and how much of the sky it covers
vec4 seen(vec3 d) {
    float b = dot(d, Core);
    if (b <= 0.0 && dot(Core, Core) > 4.0 * Radius * Radius) return vec4(0.0);
    float lost = clamp(Mist * (0.35 + 1.4 * exp(-max(d.y, 0.0) * 5.5)), 0.0, 0.97), ring = 0.0;
    // the air between: the lower it stands, the more of the sky lies before it
    lost = 1.0 - (1.0 - lost) * (1.0 - Tone * min(0.10 + 1.15 * exp(-max(d.y, 0.0) * 4.4), 1.0));
    if (b > 0.0) {
        float x = (sqrt(max(dot(Core, Core) - b * b, 0.0)) - Radius) / Radius;
        ring = x > 0.0 ? exp(-x * 24.0) * 0.7 + exp(-x * 6.0) * 0.28 : 0.9;
        ring *= (smoothstep(-0.75, 0.6, dot(normalize(d * b - Core), Sun)) * 0.85 + 0.15) * (1.0 - lost * 0.6);
    }
    vec4 e = ball(d);
    e.a *= 1.0 - lost;
    return vec4(Air * ring * (1.0 - e.a) + e.rgb * e.a, ring * (1.0 - e.a) + e.a);
}

void main() {
    int n = Fine < 1.5 ? 1 : 2;
    vec3 x = dFdx(way) * 0.5, y = dFdy(way) * 0.5, w = n == 1 ? way : way - 0.5 * (x - y);
    vec4 all = vec4(0.0);
    for (int i = 0; i < n; i++) all += seen(normalize(w + (x - y) * float(i)));
    fragColor = all / float(n);
}
