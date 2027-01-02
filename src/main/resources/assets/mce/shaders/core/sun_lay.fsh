#version 150

// Lays the light of the sun on the picture (D212). Part 0: on the land, twice as strong as it is written, so a half leaves
// everything as it is; 2 the rays in the air.
in vec3 way;

uniform sampler2D Depth, Ground, Half, Rays;
uniform mat4 Back;
uniform vec3 Eye, Inside, SunAt, Shade, Bright, Beam;
uniform float Part, Much, Far;

out vec4 fragColor;

float h2(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float ground(vec2 c) {
    vec4 t = texelFetch(Ground, ivec2(floor(c)) & 255, 0);
    return t.r * 65280.0 + t.g * 255.0 - 64.0;
}

float most(vec3 v) { return max(v.x, max(v.y, v.z)); }

vec3 seen(ivec2 at) {
    ivec2 size = textureSize(Depth, 0);
    at = clamp(at, ivec2(0), size - 1);
    vec4 p = Back * vec4(vec3((vec2(at) + 0.5) / vec2(size), texelFetch(Depth, at, 0).r) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

// the way a face looks, taken from the side where the picture does not break off
vec3 face(ivec2 at, vec3 p) {
    vec3 a = seen(at + ivec2(1, 0)) - p, b = p - seen(at - ivec2(1, 0));
    vec3 c = seen(at + ivec2(0, 1)) - p, e = p - seen(at - ivec2(0, 1));
    ivec2 last = textureSize(Depth, 0) - 1;
    bool right = at.x < 1 || at.x < last.x && dot(a, a) < dot(b, b);
    bool up = at.y < 1 || at.y < last.y && dot(c, c) < dot(e, e);
    vec3 n = cross(right ? a : b, up ? c : e);
    float l = length(n);
    if (l < 1e-12) return vec3(0.0, 1.0, 0.0);
    n /= l;
    return dot(n, p) > 0.0 ? -n : n;
}

// a face of a block looks straight one way; light on it has the dots of its picture, as long as these can be seen
vec3 dots(vec3 to, float far, inout vec3 n) {
    vec3 whole = abs(n);
    if (most(whole) <= 0.985) return to;
    n = sign(n) * step(0.5, whole);
    vec3 w = Inside + to;
    return mix(mix((floor(w * 16.0) + 0.5) / 16.0, w, step(0.5, whole)) - Inside, to, smoothstep(16.0, 40.0, far));
}

// deep under the ground there is no sun and nothing of this
float open(vec3 to) {
    float deep = 1.0 - smoothstep(9.0, 18.0, ground(Eye.xz + to.xz) - Eye.y - to.y);
    return deep * Much * smoothstep(1.0, 0.55, length(to) / Far);
}

void land() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    if (texelFetch(Depth, at, 0).r >= 1.0) discard;
    vec3 to = seen(at), l = SunAt.y > 0.0 ? SunAt : -SunAt;
    float far = length(to), much = open(to);
    if (much <= 0.0) discard;
    vec3 n = face(at, to), flat_ = n;
    dots(to, far, n);
    float faces = dot(n, l);
    vec3 falls = vec3(0.0);
    float whose = texelFetch(Half, at / 2, 0).a;
    bool body = whose > 0.1 && whose < 0.9;
    if (faces > 0.0) {
        // it was counted for one dot of four: the nearest ones that lie on the same face say how it is here
        vec2 h = gl_FragCoord.xy * 0.5 - 0.5, f = fract(h);
        ivec2 c = ivec2(floor(h)), last = textureSize(Half, 0) - 1;
        vec4 sum = vec4(0.0);
        for (int i = 0; i < 4; i++) {
            ivec2 o = ivec2(i & 1, i >> 1), q = clamp(c + o, ivec2(0), last);
            vec4 one = texelFetch(Half, q, 0);
            if (one.a < 0.5) continue;
            vec2 k = mix(1.0 - f, f, vec2(o));
            vec3 away = seen(q * 2) - to;
            float off = abs(dot(flat_, away)) * 8.0 + length(away) * 0.3;
            sum += vec4(one.rgb, 1.0) * (k.x * k.y + 0.02) / (1.0 + off * off * 400.0 / (1.0 + far * far * 0.02));
        }
        falls = (sum.a > 0.0 ? sum.rgb / sum.a : vec3(0.25)) * 2.0 * smoothstep(0.0, 0.42, faces);
    }
    // a shadow is not the same everywhere: the sky lights what looks up, the ground what looks down
    vec3 dim = Shade * mix(vec3(1.0), vec3(0.97, 1.0, 1.05), 0.5 + 0.5 * n.y) * (0.96 + 0.05 * n.y + 0.03 * n.x);
    // the game has made the sides of a body darker already, and a face has to be seen
    if (body) dim = mix(dim, vec3(0.98, 0.98, 1.0), 0.62);
    vec3 k = mix(vec3(1.0), mix(dim, Bright, falls), much);
    fragColor = vec4(k * 0.5 + (h2(gl_FragCoord.xy) - 0.5) / 255.0, 1.0);
}

// whole numbers go back, not nothing: Veil (it comes with Sable) cannot read a bare "return"
int paint() {
    if (Part < 0.5) {
        land();
        return 0;
    }
    vec2 dot_ = 1.0 / vec2(textureSize(Rays, 0)), uv = gl_FragCoord.xy / vec2(textureSize(Depth, 0));
    float sum = 0.0;
    for (int x = -1; x <= 2; x++) for (int y = -1; y <= 2; y++) sum += texture(Rays, uv + (vec2(x, y) - 0.5) * dot_ * 1.1).r;
    fragColor = vec4(Beam * sum / 16.0 * Much, 0.0);
    return 0;
}

void main() {
    paint();
}
