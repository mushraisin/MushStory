#version 150

// One coloured light (D74, D76, D174), counted for every second pixel each way: in one picture how much falls on what is
// seen, in another how much hangs in the air. light_lay puts them over the world.

uniform sampler2D Depth;
uniform sampler2D Faces;   // the way each face looks, counted once for all lamps
uniform sampler2D Grid;    // what each block does to light: layers of a cube beside each other
uniform sampler2D Shapes;  // a row for each form: what gets through it, how many boxes, their corners
uniform mat4 Back;
uniform mat4 Fwd;
uniform vec3 At;
uniform vec3 Way;          // where a cone shines
uniform vec2 Cone;         // cosines of its rim and of where it is full; -2 for a light to all sides
uniform vec3 Tint;
uniform mat4 Room;         // to the blocks of the cube
uniform float Size;        // of the cube in blocks, 0 without shadows
uniform float Columns;
uniform float Range;
uniform float Gain;
uniform float Full;        // Gain that lights a thing fully: near a lamp it comes to this and no further
uniform float Haze;
uniform sampler2D Stain;   // coloured glass before the lamp: what each dot of it lets through
uniform mat4 Pane;         // to a place on it: 0 to 1 each way, and 0 deep
uniform float Stained;
uniform float House;       // 1: the thing at the lamp is its lantern, which does not become white by its own light
uniform float Rays;        // to so many points of the lamp it is looked whether the way is free
uniform sampler2D Bodies;  // a row for each body near: the ball around it, its size, its boxes (D288)
uniform vec4 WhoA, WhoB;   // the rows of those who may stand before this lamp, -1: nobody more
uniform vec4 Day;          // of the world: 1, how much light of blocks is taken away, the least, the brightness of the options; -1 elsewhere
uniform vec3 Sky;          // the light under the open sky now
uniform float Part;        // 0 what falls on things, 1 what hangs in the air, 2 how hidden a place is, 3 the way each face looks

const int WHOLE = 255, LEAVES = 254, GLASS = 200;
const float WIDE = 0.2;    // half of a lamp: it is no point, so the farther a shadow the softer
const float BRIGHT = 0.9;  // as light as lamps make the world at most, 1 is noon
const float MOST_AIR = 0.42, MOST_BEAM = 0.6; // the glow is wide and coloured, but never a white spot

in vec2 place;

out vec4 fragColor;

vec3 Eye;                  // where all looks begin: while walking the view sways, so it is not at zero

vec3 eye() {
    vec4 p = Back * vec4(0.0, 0.0, 1.0, 0.0);
    return p.xyz / p.w;
}

vec3 point(vec2 at, float depth) {
    vec4 p = Back * vec4(at, depth * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

// each of 16 dots beside each other looks elsewhere, and light_lay puts just 16 together again: no grain is left
const int TURN[16] = int[16](0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5);

int part16() {
    ivec2 c = ivec2(gl_FragCoord.xy) & 3;
    return TURN[c.y * 4 + c.x];
}

// places evenly spread in a circle
vec2 spread(float i, float all) {
    return vec2(cos(i * 2.39996), sin(i * 2.39996)) * sqrt((i + 0.5) / all);
}

int kind(ivec3 c) {
    int n = int(Size), k = int(Columns);
    if (any(lessThan(c, ivec3(0))) || any(greaterThanEqual(c, ivec3(n)))) return 0;
    return int(texelFetch(Grid, ivec2(c.y % k * n + c.x, c.y / k * n + c.z), 0).r * 255.0 + 0.5);
}

float least(vec3 v) { return min(v.x, min(v.y, v.z)); }
float most(vec3 v) { return max(v.x, max(v.y, v.z)); }

// what is left of light after a block that is not whole; all places are within it, "turned" is one through the way
vec3 lets(int k, vec3 at, vec3 turned, vec3 lamp) {
    if (k == LEAVES) { // holes as large as two dots of the picture
        float in_ = max(most(min(-at * turned, (1.0 - at) * turned)), 0.0);
        vec3 hole = floor((at + in_ / turned) * 7.99);
        return vec3(fract(sin(dot(hole, vec3(12.99, 78.23, 37.72))) * 4375.85) > 0.4 ? 0.12 : 0.95);
    }
    vec4 head = texelFetch(Shapes, ivec2(0, k), 0);
    if (k >= GLASS) return head.rgb;
    int boxes = int(head.a * 255.0 + 0.5);
    for (int i = 0; i < boxes; i++) {
        vec3 low = texelFetch(Shapes, ivec2(1 + 2 * i, k), 0).rgb * 1.0625, high = texelFetch(Shapes, ivec2(2 + 2 * i, k), 0).rgb * 1.0625;
        if (all(greaterThan(lamp, low)) && all(lessThan(lamp, high))) continue;
        vec3 a = (low - at) * turned, b = (high - at) * turned;
        float in_ = most(min(a, b)), out_ = least(max(a, b));
        if (in_ < out_ && in_ > 0.0 && in_ < 1.0) return head.rgb;
    }
    return vec3(1.0);
}

// how much light gets from b to a, from block to block; whole blocks both are in do not count
vec3 through(vec3 a, vec3 b) {
    vec3 way = b - a;
    way += vec3(lessThan(abs(way), vec3(1e-5))) * 2e-5;
    vec3 turned = 1.0 / way, each = abs(turned), left = vec3(1.0);
    ivec3 c = ivec3(floor(a)), last = ivec3(floor(b)), go = ivec3(sign(way));
    vec3 next = mix(a - vec3(c), vec3(c) + 1.0 - a, step(0.0, way)) * each;
    for (int i = 0; i < 96; i++) {
        int k = kind(c);
        if (k == WHOLE) { if (i > 0 && c != last) return vec3(0.0); }
        else if (k > 0) {
            left *= lets(k, a - vec3(c), turned, b - vec3(c));
            if (most(left) < 0.02) return vec3(0.0);
        }
        if (c == last) break;
        if (next.x < next.y && next.x < next.z) { c.x += go.x; if (next.x > 1.0) break; next.x += each.x; }
        else if (next.y < next.z) { c.y += go.y; if (next.y > 1.0) break; next.y += each.y; }
        else { c.z += go.z; if (next.z > 1.0) break; next.z += each.z; }
    }
    return left;
}

vec3 room(vec3 p) {
    return (Room * vec4(p, 1.0)).xyz;
}

// how much of the air there is behind something; small things do not count there
vec3 open(vec3 p) {
    int k = kind(ivec3(floor(room(p))));
    return k == WHOLE ? vec3(0.0) : k == LEAVES ? vec3(0.55) : k >= GLASS ? texelFetch(Shapes, ivec2(0, k), 0).rgb : vec3(1.0);
}

// things in a place of its own: whatever the picture shows between here and the lamp
float bodies(vec3 p, vec3 way, float d, float start) {
    float far = min(max(d - 0.6, d * 0.6), 3.5); // not up to the lamp: what holds it would hide it
    if (far <= 0.1) return 1.0;
    for (int i = 0; i < 12; i++) {
        float s = (float(i) + start) / 12.0;
        vec3 q = p + way * (0.03 + s * s * far);
        vec4 c = Fwd * vec4(q, 1.0);
        if (c.w <= 0.05) break;
        vec2 uv = c.xy / c.w;
        if (any(greaterThan(abs(uv), vec2(1.0)))) break;
        float seen = length(point(uv, textureLod(Depth, uv * 0.5 + 0.5, 0.0).r) - Eye), here = length(q - Eye);
        float behind = here - seen;
        if (behind > 0.02 + 0.008 * here && behind < 0.6) return smoothstep(0.55, 1.0, s) * 0.9 + 0.06;
    }
    return 1.0;
}

vec3 turn(vec4 q, vec3 v) {
    vec3 t = 2.0 * cross(q.xyz, v);
    return v + q.w * t + cross(q.xyz, t);
}

// whether a box of one of the bodies is between a place and the lamp; "way" is the whole way
bool stands(vec3 o, vec3 way) {
    float long_ = length(way);
    vec3 l = way / long_;
    for (int i = 0; i < 8; i++) {
        int row = int(i < 4 ? WhoA[i] : WhoB[i - 4]);
        if (row < 0) return false;
        vec4 ball = texelFetch(Bodies, ivec2(0, row), 0);
        vec3 to = ball.xyz - o;
        vec3 off = to - l * clamp(dot(to, l), 0.0, long_);
        if (dot(off, off) > ball.w * ball.w) continue;
        vec4 size = texelFetch(Bodies, ivec2(1, row), 0);
        if (size.w < 0.5) { // its boxes are not just where it is seen: no shadow of it on itself
            float up = -to.y + size.y * 0.5;
            if (up > 0.07 && up < size.y + 0.15 && max(abs(to.x), abs(to.z)) < size.x) continue;
        }
        for (int k = 0; k < int(size.z); k++) {
            vec4 q = texelFetch(Bodies, ivec2(4 + 3 * k, row), 0) * vec4(-1.0, -1.0, -1.0, 1.0);
            vec3 a = turn(q, o - texelFetch(Bodies, ivec2(2 + 3 * k, row), 0).xyz), d = turn(q, l);
            vec3 wide = texelFetch(Bodies, ivec2(3 + 3 * k, row), 0).xyz, t = 1.0 / (d + vec3(lessThan(abs(d), vec3(1e-5))) * 2e-5);
            vec3 near = -a * t - abs(t) * wide, far = -a * t + abs(t) * wide;
            float in_ = most(near);
            if (in_ < least(far) && in_ > 0.015 && in_ < long_ - 0.1) return true;
        }
    }
    return false;
}

// how light the game has made a place, each colour 0 to 1: between the blocks beside it, whole ones do not count
vec3 lit(vec3 p) {
    vec3 q = p - 0.5;
    ivec3 c = ivec3(floor(q));
    vec3 f = q - vec3(c);
    vec2 sum = vec2(0.0);
    float all = 0.0;
    int n = int(Size), k = int(Columns);
    for (int i = 0; i < 8; i++) {
        ivec3 o = ivec3(i & 1, i >> 1 & 1, i >> 2), e = clamp(c + o, ivec3(0), ivec3(n - 1));
        vec3 t = texelFetch(Grid, ivec2(e.y % k * n + e.x, e.y / k * n + e.z), 0).rgb;
        if (t.r > 0.998) continue;
        vec3 w = mix(1.0 - f, f, vec3(o));
        float much = w.x * w.y * w.z;
        sum += t.gb * much;
        all += much;
    }
    sum /= max(all, 1e-3);
    sum = sum / (4.0 - 3.0 * sum) * (1.0 - Day.z) + Day.z; // as the game makes brightness of it
    float block = max(sum.y * (1.0 - Day.y), min(sum.y, 0.035 + 0.045 * sum.y));
    vec3 much = clamp((sum.x * Sky + block * vec3(1.0, 0.85, 0.75)) * 0.96 + 0.03, 0.0, 1.0), not_ = 1.0 - much;
    return clamp(mix(much, 1.0 - not_ * not_ * not_ * not_, Day.w), 0.06, 1.0);
}

float cone(vec3 fromLamp) {
    return Cone.x < -1.5 ? 1.0 : smoothstep(Cone.x, Cone.y, dot(fromLamp, Way));
}

// the colour of the light after the glass; beside the glass there is none
vec3 stain(vec3 p) {
    if (Stained < 0.5) return vec3(1.0);
    vec3 a = (Pane * vec4(p, 1.0)).xyz, b = (Pane * vec4(At, 1.0)).xyz;
    float t = a.z / (a.z - b.z);
    if (t < 0.03 || t > 0.97) return vec3(0.0); // on the glass itself, or on this side of it
    vec2 uv = mix(a.xy, b.xy, t);
    if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) return vec3(0.0);
    return texture(Stain, uv).rgb;
}

float fall(float d) {
    float near = clamp(1.0 - (d * d) / (Range * Range), 0.0, 1.0);
    return near * near / (0.6 + 13.0 * d * d / (Range * Range)); // a far one is not only longer but stronger
}

// near a flame light is yellow, at its rim deep orange; a blue one gets deeper too, a white one stays as it is
vec3 hue(float d) {
    vec3 c = pow(Tint, vec3(mix(0.85, House > 0.1 && House < 0.5 ? 1.35 : 1.8, smoothstep(0.0, 0.8, d / Range))));
    return c * most(Tint) / max(most(c), 1e-3);
}

// in the world: by day things keep their own colours and are only warmed, in the dark the light has its full colour
vec3 warm(float d, float was) {
    vec3 c = pow(Tint, vec3(mix(0.7, 1.45, smoothstep(0.0, 0.75, d / Range)) * mix(1.15, 0.5, smoothstep(0.3, 0.85, was))));
    return c / max(most(c), 1e-3);
}

vec3 seen(ivec2 pixel) {
    pixel = clamp(pixel, ivec2(0), textureSize(Depth, 0) - 1);
    return point((vec2(pixel) + 0.5) / vec2(textureSize(Depth, 0)) * 2.0 - 1.0, texelFetch(Depth, pixel, 0).r);
}

// the way a face looks, taken from the side where the picture does not break off
vec3 face(ivec2 pixel, vec3 p) {
    vec3 a = seen(pixel + ivec2(1, 0)) - p, b = p - seen(pixel - ivec2(1, 0));
    vec3 c = seen(pixel + ivec2(0, 1)) - p, e = p - seen(pixel - ivec2(0, 1));
    ivec2 last = textureSize(Depth, 0) - 1; // beyond the rim of the picture nothing is known
    bool right = pixel.x < 1 || pixel.x < last.x && dot(a, a) < dot(b, b);
    bool up = pixel.y < 1 || pixel.y < last.y && dot(c, c) < dot(e, e);
    vec3 n = cross(right ? a : b, up ? c : e);
    n /= max(length(n), 1e-9);
    return dot(n, p - Eye) > 0.0 ? -n : n;
}

// what hangs in the air has more colour than what falls on things, else it looks like milk
vec3 deep() {
    vec3 c = pow(Tint, vec3(1.7));
    return c * most(Tint) / max(most(c), 1e-3);
}

// corners and what stands on something get less of all light; from one point to the next it is looked elsewhere
float hidden(ivec2 pixel, vec3 p) {
    vec3 n = texelFetch(Faces, pixel / 2, 0).xyz;
    float far = length(p - Eye), sum = 0.0;
    float wide = 0.45 * abs(Fwd[1][1] / max((Fwd * vec4(p, 1.0)).w, 0.05)); // a little less than half a block
    vec2 shape = vec2(float(textureSize(Depth, 0).y) / float(textureSize(Depth, 0).x), 1.0);
    vec2 mid = (vec2(pixel) + 0.5) / vec2(textureSize(Depth, 0));
    for (int i = 0; i < 12; i++) {
        vec2 uv = mid + spread(float(part16() + 16 * i), 192.0) * min(wide, 0.6) * 0.5 * shape;
        vec3 to = point(uv * 2.0 - 1.0, texture(Depth, uv).r) - p;
        float d = length(to);
        sum += max(dot(n, to) / max(d, 1e-4) - 0.12, 0.0) * smoothstep(0.75, 0.2, d);
    }
    return clamp(1.0 - sum / 12.0 * 2.6, 0.0, 1.0);
}

vec4 falls(ivec2 pixel, vec3 p) {
    vec3 toLamp = At - p;
    float d = length(toLamp);
    if (d >= Range) return vec4(0.0);
    vec3 way = toLamp / max(d, 1e-4);
    float strength = fall(d) * cone(-way);
    if (strength * Gain < 0.004) return vec4(0.0);
    vec3 n = texelFetch(Faces, pixel / 2, 0).xyz, left = vec3(1.0);
    float faces = dot(n, way);
    // the lantern itself: its flame colours the metal around it, more it does not get
    // the flame of a torch in the world, and what holds it
    if (House > 0.1 && House < 0.5 && d < 0.5) return vec4(hue(0.0) * Full * 1.6 * smoothstep(0.55, 0.1, d), 1.0) * cone(-way);
    if (House > 0.5 && d < 0.6 && faces < 0.15) return vec4((Tint - 1.0) * 0.75, 1.0) * smoothstep(0.6, 0.4, d);
    strength *= Size > 0.0 ? 0.2 + 0.8 * max(faces, 0.0) : 0.3 + 0.7 * max(faces, 0.0);
    if (Size > 0.0) {
        strength *= smoothstep(-0.05, 0.1, faces); // a wall does not light up from behind
        if (strength * Gain < 0.002) return vec4(0.0);
        // pixels side by side look at other parts of the lamp
        vec3 u = normalize(cross(way, abs(way.y) < 0.9 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0))), v = cross(way, u);
        vec3 from = p + n * 0.03, start = room(from), off = vec3(0.0);
        float wide = min(WIDE, d * 0.3);
        left = vec3(0.0);
        bool someone = Day.x >= 0.0 || WhoA.x > -0.5;
        for (float i = 0.0; i < Rays; i++) {
            vec2 c = spread(float(part16()) + 16.0 * i, 16.0 * Rays) * wide;
            off = u * c.x + v * c.y;
            vec3 one = through(start, room(At + off));
            if (someone && most(one) > 0.0 && stands(from, At + off - from)) continue;
            left += one;
        }
        left /= Rays;
        if (!someone && strength * Gain * most(left) > 0.002 && dot(p - Eye, p - Eye) < 784.0)
            left *= bodies(from, normalize(At + off - from), d, fract(float(part16()) / 16.0));
    }
    float much = 1.0 - exp(-strength * Gain / Full);
    if (Day.x >= 0.0) { // a lamp makes a thing as light as the day would, no lighter; by day there is little left to do
        vec3 had = lit(room(p + n * 0.55));
        float was = dot(had, vec3(0.3, 0.59, 0.11));
        much = 1.0 - pow(1.0 - much, 3.6); // eyes get used to the dark
        vec3 more = warm(d, was) * max(mix(1.05, BRIGHT, smoothstep(0.2, 0.6, was)) - was, 0.1);
        return vec4(more / had * much * left * stain(p), clamp(much * most(left), 0.0, 1.0));
    }
    return vec4(hue(d) * Full * much * left * stain(p), clamp(much * (0.5 + 0.9 * most(left)), 0.0, 1.0)); // a shadow is not all blue
}

// the glow in the air: light gathered along the look, up to what stands in the way
vec3 air(vec3 p, float far, float grain) {
    vec3 sum = vec3(0.0);
    vec3 look = normalize(p - Eye), lamp = At - Eye;
    float along = dot(lamp, look);
    float off2 = max(dot(lamp, lamp) - along * along, 0.0);
    if (Cone.x < -1.5) {
        float off = sqrt(off2 + 0.09); // a lamp is no point: no white dot in its middle
        float air = (atan((far - along) / off) + atan(along / off)) / off;
        air *= pow(clamp(1.0 - off / (Range * 0.55), 0.0, 1.0), 2.0);
        sum += deep() * MOST_AIR * (1.0 - exp(-air * Haze * 0.047 / MOST_AIR));
    } else if (off2 < Range * Range && Haze > 0.0) {
        float half_ = sqrt(Range * Range - off2);
        float a = max(along - half_, 0.0), b = min(along + half_, far);
        // only the part of the look that is inside the cone
        float c2 = Cone.x * Cone.x, lw = dot(look, Way), aw = -dot(lamp, Way);
        float qa = lw * lw - c2, qb = lw * aw + along * c2, qc = aw * aw - dot(lamp, lamp) * c2;
        float disc = qb * qb - qa * qc;
        if (disc < 0.0) b = a;
        else {
            float s0 = (-qb - sqrt(disc)) / qa, s1 = (-qb + sqrt(disc)) / qa;
            float near_ = min(s0, s1), far_ = max(s0, s1);
            if (qa < 0.0) { a = max(a, near_); b = min(b, far_); }
            else if (lw > 0.0) a = max(a, far_);
            else b = min(b, near_);
        }
        if (b > a) {
            vec3 air = vec3(0.0);
            float each = (b - a) / 12.0;
            for (int i = 0; i < 12; i++) {
                vec3 q = look * (a + (float(i) + grain) * each);
                vec3 out_ = q - lamp;
                float r = length(out_), in_ = cone(out_ / max(r, 1e-4));
                if (in_ <= 0.0 || r > Range) continue;
                vec3 open_ = vec3(1.0);
                if (Size > 0.0)
                    for (int k = 1; k < 6; k++) open_ *= open(At + out_ * (float(k) + grain - 0.5) / 6.0);
                air += in_ * open_ * (1.0 - r / Range) / (1.0 + 8.0 * r * r / (Range * Range)) * each * stain(q + Eye);
            }
            sum += Tint * MOST_BEAM * (1.0 - exp(-air * Haze * 0.13 / MOST_BEAM));
        }
    }
    return sum;
}

void main() {
    Eye = eye();
    ivec2 pixel = ivec2(gl_FragCoord.xy) * 2;
    float depth = texelFetch(Depth, pixel, 0).r;
    vec3 p = point((vec2(pixel) + 0.5) / vec2(textureSize(Depth, 0)) * 2.0 - 1.0, depth);
    float grain = (float(part16()) + 0.5) / 16.0, far = depth < 1.0 ? length(p - Eye) : 1e4;
    if (Part > 2.5) fragColor = vec4(depth < 1.0 ? face(pixel, p) : vec3(0.0, 1.0, 0.0), 1.0);
    else if (Part > 1.5) fragColor = vec4(depth < 1.0 ? hidden(pixel, p) : 1.0);
    else if (Part > 0.5) fragColor = vec4(max(air(p, far, grain), 0.0), 0.0);
    else fragColor = depth < 1.0 ? falls(pixel, p) : vec4(0.0);
}
