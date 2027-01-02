#version 150

// The sky of a scene (D186): Part 0 is the dome with its bright place and stars, 1 the clouds of blocks in it.
#moj_import <mce:air.glsl>

in vec3 way;

uniform vec3 Eye, Rim;
// other lands in this sky: the way to them and how wide they are, half of it as an angle
uniform vec4 LandA, LandB;
uniform float Much, Stars, Time, Part;

out vec4 fragColor;

float h2(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float n2(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(h2(i), h2(i + vec2(1.0, 0.0)), f.x), mix(h2(i + vec2(0.0, 1.0)), h2(i + vec2(1.0, 1.0)), f.x), f.y);
}

// square stars, each in its own piece of the sky
float star(vec3 d) {
    vec3 a = abs(d);
    float m = max(a.x, max(a.y, a.z));
    vec2 u = a.x == m ? d.yz / m + 3.0 * sign(d.x) : a.y == m ? d.xz / m + 9.0 * sign(d.y) : d.xy / m + 15.0 * sign(d.z);
    vec2 c = floor(u * 26.0), f = fract(u * 26.0);
    float r = h2(c);
    if (r < 0.80) return 0.0;
    vec2 at = 0.2 + 0.6 * vec2(h2(c + 3.0), h2(c + 7.0));
    float size = r > 0.985 ? 0.075 : 0.045;
    float on = step(max(abs(f.x - at.x), abs(f.y - at.y)), size);
    return on * (0.35 + 0.65 * h2(c + 11.0)) * (0.8 + 0.2 * sin(Time * 0.08 + r * 900.0));
}

// Heaps of blocks 110 blocks above the place, up to seven high. They drift, and another land that is near
// pushes them apart: they go around it and are torn at its edge.
const float WIDE = 9.0, UNDER = 110.0, TALL = 5.0;

// how far out of the edge of a land a place is seen, in its own width; what is pushed there turns around it
float edge(vec4 land, vec3 to, inout vec2 q, inout float push) {
    if (land.w <= 0.0) return 9.0;
    float off = (acos(clamp(dot(to, land.xyz), -1.0, 1.0)) - land.w) / (0.12 + land.w * 0.5);
    float force = smoothstep(0.0, 0.14, land.w), near = exp(-max(off, 0.0) * 1.3) * force;
    vec3 round = cross(land.xyz, to);
    q += round.xz * near * 34.0;
    // some of them hang before its lower edge: it stands behind them, not before
    float low = smoothstep(0.10, -0.55, (to.y - land.y) / max(sin(land.w), 0.05));
    push = max(push, force * (1.0 - smoothstep(-0.12, 0.42, off + 0.50 * low * smoothstep(0.56, 0.74, n2(to.xz / to.y * vec2(1.1, 1.5) + 50.0)))));
    push -= force * 0.30 * exp(-pow((off - 0.62) / 0.34, 2.0));
    return off;
}

// how many blocks high the cloud is over this square, 0 for none; x its lowest one, z how near a land is
vec3 heap(vec2 c) {
    vec3 to = normalize(vec3((c.x + 0.5) * WIDE - Time * 0.03, UNDER, (c.y + 0.5) * WIDE));
    vec2 q = c;
    float push = 0.0, off = min(edge(LandA, to, q, push), edge(LandB, to, q, push));
    float n = n2(q * 0.09 + 4.0) * 0.50 + n2(q * 0.23) * 0.31 + n2(q * 0.61 + 9.0) * 0.19;
    float much = n - (0.79 - 0.46 * Clouds) - push * 0.55;
    if (much <= 0.0) return vec3(0.0, 0.0, off);
    // thin at the edge, hanging lower and lower to the middle, never quite even
    float deep = ceil(min(much * 24.0 + 1.6 * (n2(c * 0.9 + 30.0) - 0.5), 4.0));
    return vec3(4.0 - max(deep, 1.0), max(deep, 1.0) + ceil(min(much * 14.0, 3.0)), off);
}

// whole numbers go back, not nothing: Veil (it comes with Sable) cannot read a bare "return"
int paint() {
    vec3 d = normalize(way);
    if (Part < 0.5) {
        vec3 c = dome(d);
        if (Stars > 0.0) c += vec3(0.85, 0.9, 1.0) * star(d) * Stars * smoothstep(0.02, 0.35, d.y);
        c += (h2(gl_FragCoord.xy) - 0.5) / 255.0;
        fragColor = vec4(c, Much);
        return 0;
    }
    if (d.y < 0.025 || Clouds <= 0.0) discard;
    vec3 from = vec3(Eye.x + Time * 0.03, Eye.y, Eye.z);
    float t0 = (UNDER - from.y) / d.y, t1 = (UNDER + TALL * 9.0 - from.y) / d.y;
    if (t1 < 0.0 || t0 > 2200.0) discard;
    t0 = max(t0, 0.0);
    vec2 p = (from.xz + d.xz * t0) / WIDE, w = d.xz / WIDE;
    vec2 c = floor(p), s = sign(w), dt = abs(1.0 / w), sd = (s * (c - p) + s * 0.5 + 0.5) * dt;
    float t = 0.0, side = 0.0, base = from.y + d.y * t0 - UNDER;
    for (int i = 0; i < 72; i++) {
        float out_ = min(sd.x, sd.y);
        vec3 h = heap(c);
        if (h.y > 0.5) {
            float in_ = (base + d.y * t) / TALL, up = (base + d.y * out_) / TALL, top = h.x + h.y;
            if (in_ < top && up > h.x) {
                bool below = in_ <= h.x + 0.001;
                float far = t0 + (below ? (h.x * TALL - base) / d.y : t);
                // thick ones are dark below, the light of the bright place comes through the thin ones
                float g = pow(max(dot(d, GlowAt), 0.0), 4.0), thin = 1.0 - h.y / 7.0;
                float shade = below ? 0.72 + 0.26 * thin : (side > 0.5 ? 0.96 : 0.86) + 0.12 * clamp((in_ - h.x) / h.y, 0.0, 1.0);
                vec3 col = Cloud * (shade + 0.04 * h2(c));
                col += Glow * (g * (below ? 0.10 + 0.26 * thin : 0.34) + (below ? 0.02 : 0.07));
                col += Rim * exp(-max(h.z, 0.0) * 2.2) * smoothstep(-0.30, 0.0, h.z) * (below ? 0.07 : 0.20);
                float a = (0.70 + 0.24 * min(h.y / 4.0, 1.0)) * exp(-far * 0.0006) * smoothstep(2200.0, 700.0, far);
                col = mix(dome(d), col, exp(-far * 0.0006));
                fragColor = vec4(col, Much * a);
                return 0;
            }
        }
        t = out_;
        side = sd.x < sd.y ? 1.0 : 0.0;
        if (sd.x < sd.y) {
            sd.x += dt.x;
            c.x += s.x;
        } else {
            sd.y += dt.y;
            c.y += s.y;
        }
        if (t0 + t > t1) break;
    }
    discard;
    return 0;
}

void main() {
    paint();
}
