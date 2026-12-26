// The blocks around the player for the light of the sun (D212); their forms are those of LightShapes.
uniform sampler2D Heaps, Ground, Grid, Filled, Shapes;
// where the eye is over the ground (its x and z modulo 256), over the clouds, and in the grid of blocks
uniform vec3 Eye, Drift, Inside, First;
uniform float Roof, Clouds;

const float WIDE = 9.0, TALL = 5.0;
const vec3 ROOM = vec3(192.0, 128.0, 192.0);
const int WHOLE = 255, LEAVES = 254, WATER = 253, GLASS = 200;

float h2(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float heap(vec2 c) {
    vec4 t = texelFetch(Heaps, ivec2(c) & 511, 0);
    float much = (t.r * 65280.0 + t.g * 255.0) / 65535.0 - (0.79 - 0.46 * Clouds);
    if (much <= 0.0) return 0.0;
    float deep = max(ceil(min(much * 24.0 + 1.6 * (t.b - 0.5), 4.0)), 1.0);
    return (deep + ceil(min(much * 14.0, 3.0))) * TALL;
}

float ground(vec2 c) {
    vec4 t = texelFetch(Ground, ivec2(floor(c)) & 255, 0);
    return t.r * 65280.0 + t.g * 255.0 - 64.0;
}

float least(vec3 v) { return min(v.x, min(v.y, v.z)); }
float most(vec3 v) { return max(v.x, max(v.y, v.z)); }

// 16 blocks each way: nothing in them, all solid, or something
int piece(ivec3 c, out ivec2 at) {
    ivec3 s = (c / 16 + ivec3(First)) % ivec3(12, 8, 12);
    int i = s.x + 12 * (s.z + 12 * s.y);
    at = ivec2(i % 36, i / 36);
    return int(texelFetch(Filled, at, 0).r * 255.0 + 0.5);
}

int kind(ivec3 c, ivec2 at) {
    c &= 15;
    return int(texelFetch(Grid, at * 64 + ivec2(c.y % 4 * 16 + c.x, c.y / 4 * 16 + c.z), 0).r * 255.0 + 0.5);
}

// what is left of the light after a block that is not whole; "at" is where the ray enters it
vec3 lets(int k, vec3 at, vec3 l, vec3 turned) {
    if (k == LEAVES) {
        vec3 dot_ = floor((at + l * 0.02) * 7.99);
        return vec3(fract(sin(dot(dot_, vec3(12.99, 78.23, 37.72))) * 4375.85) > 0.36 ? 0.10 : 0.96);
    }
    vec4 head = texelFetch(Shapes, ivec2(0, k), 0);
    if (k >= GLASS) return head.rgb;
    int boxes = int(head.a * 255.0 + 0.5);
    for (int i = 0; i < boxes; i++) {
        vec3 a = (texelFetch(Shapes, ivec2(1 + 2 * i, k), 0).rgb * 1.0625 - at) * turned;
        vec3 b = (texelFetch(Shapes, ivec2(2 + 2 * i, k), 0).rgb * 1.0625 - at) * turned;
        float in_ = most(min(a, b)), out_ = least(max(a, b));
        if (in_ < out_ && out_ > 0.002 && in_ > -0.004) return head.rgb;
    }
    return vec3(1.0);
}

// from a place in the grid towards the sun, from block to block and over empty pieces at once
vec3 through(vec3 o, vec3 l) {
    vec3 turned = 1.0 / (l + vec3(lessThan(abs(l), vec3(1e-5))) * 2e-5), left = vec3(1.0), ahead = step(0.0, l);
    float t = 0.0, top = Roof - Eye.y + Inside.y;
    ivec3 was = ivec3(-1);
    ivec2 at = ivec2(0);
    int full = 0;
    for (int i = 0; i < 72; i++) {
        vec3 p = o + l * (t + 0.0008);
        if (p.y > top || any(lessThan(p, vec3(0.0))) || any(greaterThanEqual(p, ROOM))) break;
        ivec3 c = ivec3(p), in_ = c >> 4;
        if (in_ != was) {
            was = in_;
            full = piece(c, at);
        }
        if (full == 255) return vec3(0.0);
        float wide = 16.0;
        if (full > 0) {
            wide = 1.0;
            int k = kind(c, at);
            if (k == WHOLE) return vec3(0.0);
            if (k > 0) {
                left *= lets(k, o + l * t - vec3(c), l, turned);
                if (most(left) < 0.03) return vec3(0.0);
            }
        }
        t = least(((floor(p / wide) + ahead) * wide - o) * turned);
    }
    return left;
}

float cloud(vec3 to, vec3 l) {
    vec2 q = (Drift.xz + to.xz + l.xz / max(l.y, 0.15) * (15.0 - Drift.y - to.y)) / WIDE;
    vec2 f = fract(q - 0.5), b = floor(q - 0.5);
    f = smoothstep(0.2, 0.8, f);
    vec4 e = min(vec4(heap(b), heap(b + vec2(1.0, 0.0)), heap(b + vec2(0.0, 1.0)), heap(b + 1.0)) / 15.0, 1.0);
    return mix(mix(e.x, e.y, f.x), mix(e.z, e.w, f.x), f.y);
}

// what is in the block at a place of the grid; -1 where the grid ends
int block(vec3 g) {
    if (any(lessThan(g, vec3(0.0))) || any(greaterThanEqual(g, ROOM))) return -1;
    ivec3 c = ivec3(g);
    ivec2 at;
    int full = piece(c, at);
    return full == 0 ? 0 : full == 255 ? WHOLE : kind(c, at);
}

float knot(vec2 p, float round_) {
    vec2 c = floor(p), f = p - c;
    f = f * f * (3.0 - 2.0 * f);
    vec4 e = vec4(h2(mod(c, round_)), h2(mod(c + vec2(1.0, 0.0), round_)), h2(mod(c + vec2(0.0, 1.0), round_)), h2(mod(c + 1.0, round_)));
    return mix(mix(e.x, e.y, f.x), mix(e.z, e.w, f.x), f.y);
}

// how high water stands at a place over the ground; it comes round after 256 blocks and after a day
float wave(vec2 w, float time) {
    float t = time / 24000.0;
    return 0.52 * knot(w * 0.5 + vec2(9.0, 4.0) * 128.0 * t, 128.0)
        + 0.32 * knot(w + vec2(-7.0, 8.0) * 256.0 * t, 256.0) + 0.16 * knot(w * 2.0 + vec2(5.0, -8.0) * 512.0 * t, 512.0);
}
