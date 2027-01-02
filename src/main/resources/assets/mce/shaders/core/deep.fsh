#version 150

// The dark around the glass moth (D141): mist, the light that falls through the wing into it, and far off the pieces of
// memories that are gone. It is painted small, so that its dots are as large as those of everything else.
uniform sampler2D Stain;   // the coloured glass, and the lamp before it
uniform sampler2D Deep;    // the small picture, when it is laid under the rest
uniform mat4 Back;
uniform mat4 There;
uniform mat4 Pane;
uniform vec3 From;         // the middle of the place, seen from the camera
uniform vec3 Lamp;
uniform vec3 Glow;         // where the moth is
uniform float Time;
uniform float Lay;

in vec2 place;

out vec4 fragColor;

const vec3 NIGHT = vec3(0.008, 0.014, 0.034), BLUE = vec3(0.16, 0.36, 0.86), PALE = vec3(0.62, 0.80, 1.0);
const int SHARDS = 15;

float rnd(vec3 p) {
    return fract(sin(dot(p, vec3(127.1, 311.7, 74.7))) * 43758.5453);
}

float noise(vec3 p) {
    vec3 c = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec4 a = vec4(rnd(c), rnd(c + vec3(1, 0, 0)), rnd(c + vec3(0, 1, 0)), rnd(c + vec3(1, 1, 0)));
    vec4 b = vec4(rnd(c + vec3(0, 0, 1)), rnd(c + vec3(1, 0, 1)), rnd(c + vec3(0, 1, 1)), rnd(c + vec3(1, 1, 1)));
    vec4 m = mix(a, b, f.z);
    vec2 n = mix(m.xy, m.zw, f.y);
    return mix(n.x, n.y, f.x);
}

float mist(vec3 p) {
    p += vec3(Time * 0.05, Time * 0.012, Time * 0.02);
    return noise(p * 0.8) * 0.65 + noise(p * 2.1 + 7.0) * 0.35;
}

// the colour the light has there after the glass; before the glass it has none
vec3 thrown(vec3 p) {
    vec3 a = (Pane * vec4(p, 1.0)).xyz, b = (Pane * vec4(Lamp, 1.0)).xyz;
    float t = a.z / (a.z - b.z), d = length(p - Lamp);
    if (a.z * b.z >= 0.0) return vec3(0.0);
    vec2 uv = mix(a.xy, b.xy, t);
    vec2 in_ = smoothstep(vec2(0.0), vec2(0.04), uv) * smoothstep(vec2(0.0), vec2(0.04), 1.0 - uv);
    return texture(Stain, clamp(uv, 0.0, 1.0)).rgb * in_.x * in_.y / (1.0 + d * d * 0.045);
}

// a broken piece of glass: how deep a place is in it
float piece(vec2 p, float seed) {
    float d = 1e3;
    float sides = 4.0 + floor(rnd(vec3(seed, 2.0, 1.0)) * 2.0);
    for (float i = 0.0; i < sides; i++) {
        float a = (i + rnd(vec3(seed, i, 5.0)) * 0.6) / sides * 6.2832;
        d = min(d, 0.34 + 0.46 * rnd(vec3(seed, i, 9.0)) - dot(p, vec2(cos(a), sin(a))));
    }
    return d;
}

vec3 shards(vec2 uv) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < SHARDS; i++) {
        float s = float(i), far = 3.0 + 9.0 * rnd(vec3(s, 1.0, 3.0));
        vec3 at = vec3((rnd(vec3(s, 4.0, 1.0)) - 0.42) * (6.0 + far * 1.1), 0.7 + rnd(vec3(s, 7.0, 2.0)) * (2.6 + far * 0.28), -far);
        at.y += sin(Time * 0.17 + s * 2.1) * 0.12;
        vec4 c = There * vec4(at + From, 1.0);
        if (c.w <= 0.0) continue;
        float turn = Time * (0.10 + 0.12 * rnd(vec3(s, 3.0, 3.0))) + s * 1.7, thin = cos(turn);
        vec2 p = (uv - c.xy / c.w) * vec2(1.7778, 1.0) * c.w / (0.36 + 0.50 * rnd(vec3(s, 8.0, 8.0)));
        float lean = s * 2.4 + sin(Time * 0.11 + s) * 0.2;
        p = mat2(cos(lean), -sin(lean), sin(lean), cos(lean)) * p;
        p.x /= max(abs(thin), 0.34);
        float d = piece(p, s);
        if (d <= 0.0) continue;
        float dim = 1.0 / (1.0 + far * 0.16), glint = pow(max(0.0, sin(turn + 0.8)), 24.0);
        vec3 own = BLUE * 0.055 + PALE * (0.05 * smoothstep(0.35, 0.0, d + p.y * 0.2) + 0.30 * glint);
        own += PALE * 0.13 * step(d, 0.10) * (0.4 + 0.6 * step(0.0, p.y - p.x));
        sum += (own + thrown(at + From) * 0.7) * dim * (uv.x > 0.3 ? 0.7 : 1.7);
    }
    return sum;
}

// whole numbers go back, not nothing: Veil (it comes with Sable) cannot read a bare "return"
int paint() {
    if (Lay > 0.5) {
        fragColor = vec4(texture(Deep, place * 0.5 + 0.5).rgb, 1.0);
        return 0;
    }
    ivec2 q = ivec2(gl_FragCoord.xy) & 3;
    int o = q.x ^ q.y, b = (o & 1) << 3 | (q.y & 1) << 2 | (o & 2) | (q.y & 2) >> 1;
    vec4 a = Back * vec4(place, 0.5, 1.0), e = Back * vec4(0.0, 0.0, 1.0, 0.0);
    vec3 eye = e.xyz / e.w, way = normalize(a.xyz / a.w - eye);

    // the further down, the lighter: there the mist lies on the water
    float low = exp(-abs(way.y + 0.02) * 7.0), side = exp(-pow((way.x - 0.05) * 1.7, 2.0));
    vec3 c = NIGHT + BLUE * 0.15 * low * side;
    vec3 g = normalize(Glow - eye);
    c += BLUE * 0.15 * exp(-(1.0 - dot(way, g)) * 30.0);

    // through the mist
    vec3 light = vec3(0.0);
    float haze = 0.0, grain = (float(b) + 0.5) / 16.0;
    for (int i = 0; i < 24; i++) {
        float t = 2.2 + (float(i) + grain) * 0.40;
        vec3 p = eye + way * t, h = p - From;
        if (h.y < 0.12) break;
        float m = mist(h);
        haze += m * m * m * exp(-h.y * 0.55);
        // the light before the glass
        vec3 l = Glow - Lamp;
        float k = dot(p - Lamp, l) / dot(l, l);
        if (k > 0.0 && k < 1.0) light += PALE * 0.34 * m * exp(-pow(length(p - Lamp - l * k) / (0.10 + 0.55 * k), 2.0)) * k;
    }
    // and behind it: a narrow part of the way, so that is looked at closely
    vec3 beam = vec3(0.0);
    for (int i = 0; i < 44; i++) {
        vec3 p = eye + way * (3.3 + (float(i) + grain) * 0.10);
        if (p.y - From.y < 0.12) break;
        beam += thrown(p);
    }
    float wisp = mist((eye + way * 5.2 - From) * vec3(1.5, 0.8, 1.5));
    beam = max(vec3(0.0), mix(vec3(dot(beam, vec3(0.33))), beam, 2.1)); // the colours lie behind each other and would go grey
    light += beam * (0.025 + 0.15 * wisp * wisp);
    c += BLUE * haze * 0.045 * (0.35 + side) + light * 0.55;
    c += shards(place);

    // few tones, mixed dot by dot
    vec3 tones = sqrt(max(c, 0.0)) * 34.0;
    tones = floor(tones + (float(b) + 0.5) / 16.0) / 34.0;
    fragColor = vec4(tones * tones, 1.0);
    return 0;
}

void main() {
    paint();
}
