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
uniform float Part;        // 0 what falls on things, 1 what hangs in the air, 2 how hidden a place is, 3 the way each face looks

const int WHOLE = 255, LEAVES = 254, GLASS = 200;
const float WIDE = 0.17;   // half of a lamp: it is no point, so the farther a shadow the softer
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

float noise(vec2 at) {
    return fract(52.9829189 * fract(dot(at, vec2(0.06711056, 0.00583715))));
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

// bodies and things: whatever the picture shows between here and the lamp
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
float hidden(ivec2 pixel, vec3 p, float grain) {
    vec3 n = texelFetch(Faces, pixel / 2, 0).xyz;
    float far = length(p - Eye), sum = 0.0;
    float wide = 0.45 * abs(Fwd[1][1] / max((Fwd * vec4(p, 1.0)).w, 0.05)); // a little less than half a block
    vec2 shape = vec2(float(textureSize(Depth, 0).y) / float(textureSize(Depth, 0).x), 1.0);
    vec2 mid = (vec2(pixel) + 0.5) / vec2(textureSize(Depth, 0));
    for (int i = 0; i < 12; i++) {
        float a = (grain + float(i) * 0.38197) * 6.2832, r = sqrt((float(i) + 0.5) / 12.0);
        vec2 uv = mid + vec2(cos(a), sin(a)) * r * min(wide, 0.6) * 0.5 * shape;
        vec3 to = point(uv * 2.0 - 1.0, texture(Depth, uv).r) - p;
        float d = length(to);
        sum += max(dot(n, to) / max(d, 1e-4) - 0.12, 0.0) * smoothstep(0.75, 0.2, d);
    }
    return clamp(1.0 - sum / 12.0 * 2.6, 0.0, 1.0);
}

vec4 falls(ivec2 pixel, vec3 p, float grain) {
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
        for (float i = 0.0; i < Rays; i++) {
            float a = (grain + i * 0.38197) * 6.2832, r = sqrt((i + 0.5) / Rays) * wide;
            off = (u * cos(a) + v * sin(a)) * r;
            vec3 one = through(start, room(At + off));
            left += one;
        }
        left /= Rays;
        // one look for bodies is enough, its grain is smoothed; far away their small shadows are not seen
        if (strength * Gain * most(left) > 0.002 && dot(p - Eye, p - Eye) < 784.0)
            left *= bodies(from, normalize(At + off - from), d, fract(grain * 7.13));
    }
    float much = 1.0 - exp(-strength * Gain / Full);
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
    float grain = noise(gl_FragCoord.xy), far = depth < 1.0 ? length(p - Eye) : 1e4;
    if (Part > 2.5) fragColor = vec4(depth < 1.0 ? face(pixel, p) : vec3(0.0, 1.0, 0.0), 1.0);
    else if (Part > 1.5) fragColor = vec4(depth < 1.0 ? hidden(pixel, p, grain) : 1.0);
    else if (Part > 0.5) fragColor = vec4(max(air(p, far, grain), 0.0), 0.0);
    else fragColor = depth < 1.0 ? falls(pixel, p, grain) : vec4(0.0);
}
