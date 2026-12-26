#version 150

// Water (D213): small waves with the dots of a block, the sky, the clouds and the shores in it, sparks of the sun, and
// deeper water darker. It is laid over the water of the game, whose picture stays under it.
#moj_import <mce:blocks.glsl>

in vec3 way;

uniform sampler2D Depth, Surface, Picture;
uniform mat4 Back, Fwd;
uniform vec3 Low, Middle, High, Glow, Cloud, SunAt, Beam;
uniform float Much, Far, Time, Sea;

out vec4 fragColor;

vec3 place(vec2 uv, float depth) {
    vec4 p = Back * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

vec3 dome(vec3 d) {
    vec3 c = d.y < 0.28 ? mix(Low, Middle, smoothstep(0.0, 0.28, d.y)) : mix(Middle, High, smoothstep(0.28, 1.0, d.y));
    float g = max(dot(d, SunAt), 0.0);
    return c + Glow * (pow(g, 7.0) * 0.30 + pow(g, 60.0) * 0.16);
}

// what the picture shows in the way of a mirrored look; its last number says how sure that is
vec4 shore(vec3 p, vec3 r, float grain) {
    float was = 0.0;
    for (int i = 1; i <= 16; i++) {
        float s = (float(i) - 0.75 + 0.5 * grain) / 16.0, t = 0.3 + s * s * 56.0;
        vec4 c = Fwd * vec4(p + r * t, 1.0);
        if (c.w < 0.05) break;
        vec2 uv = c.xy / c.w * 0.5 + 0.5;
        if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) break;
        float depth = texture(Depth, uv).r;
        float behind = length(p + r * t) - length(place(uv, depth));
        if (depth < 1.0 && behind > 0.05 && behind < 1.5 + (t - was) * 1.5) {
            vec2 rim = smoothstep(vec2(0.0), vec2(0.12), uv) * smoothstep(vec2(1.0), vec2(0.88), uv);
            return vec4(texture(Picture, uv).rgb, rim.x * rim.y);
        }
        was = t;
    }
    return vec4(0.0);
}

void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    float over = texelFetch(Surface, at, 0).r, under = texelFetch(Depth, at, 0).r;
    if (over >= under) discard;
    vec2 size = vec2(textureSize(Depth, 0)), uv = gl_FragCoord.xy / size;
    vec3 p = place(uv, over), d = normalize(p);
    float far = length(p);
    if (p.y > -0.02) discard; // only from above
    int what = block(Inside + p - vec3(0.0, 0.06, 0.0));
    if (what == -1 ? abs(Eye.y + p.y - Sea) > 0.03 + far * 0.004 : what != WATER) discard;
    if (what == WATER && block(Inside + p + vec3(0.0, 0.2, 0.0)) == WATER) discard; // the side of a fall
    vec2 w = Eye.xz + p.xz, dots = (floor(w * 16.0) + 0.5) / 16.0;
    w = mix(dots, w, smoothstep(14.0, 34.0, far));
    float h = wave(w, Time), e = 0.25;
    vec2 lean = vec2(wave(w + vec2(e, 0.0), Time) - h, wave(w + vec2(0.0, e), Time) - h) / e;
    vec3 n = normalize(vec3(-lean * 0.16 / (1.0 + far * 0.035), 1.0).xzy);
    vec3 r = reflect(d, n);
    r = normalize(vec3(r.x, abs(r.y) + 0.01, r.z));
    // under a roof there is no sky to be seen in it
    float open = 1.0 - smoothstep(0.5, 6.0, ground(Eye.xz + p.xz) - Eye.y - p.y);
    vec3 was = texelFetch(Picture, at, 0).rgb;
    vec3 sky = mix(dome(r), Cloud, 0.75 * cloud(p, r) * smoothstep(0.02, 0.2, r.y));
    vec4 land = shore(p, r, h2(gl_FragCoord.xy));
    float mirror = 0.04 + 0.92 * pow(1.0 - max(dot(-d, n), 0.0), 3.0);
    float thick = under >= 1.0 ? 40.0 : length(place(uv, under)) - far, deep = 1.0 - exp(-thick * 0.16);
    vec3 c = was * mix(vec3(1.08, 1.10, 1.06), vec3(0.66, 0.88, 0.86), deep);
    c = mix(c, mix(sky, land.rgb, land.a), mirror * max(open, land.a));
    // the rim of the water where it meets the land
    float low = thick * max(-d.y, 0.05) + (h - 0.5) * 0.18;
    c += (0.10 + 0.5 * was) * 0.45 * smoothstep(0.17, 0.05, low) * smoothstep(48.0, 20.0, far);
    float spark = pow(max(dot(r, SunAt), 0.0), 260.0) * 0.9 + pow(max(dot(r, SunAt), 0.0), 24.0) * 0.10;
    if (spark > 0.01 && open > 0.0 && SunAt.y > 0.0) {
        vec3 lit = what == WATER ? through(Inside + p + vec3(0.0, 0.05, 0.0), SunAt) : vec3(1.0);
        c += Beam * lit * spark * open * (1.0 - 0.8 * cloud(p, SunAt));
    }
    c = mix(was, c, Much * smoothstep(1.0, 0.8, far / Far));
    fragColor = vec4(c + (h2(gl_FragCoord.xy) - 0.5) / 255.0, 1.0);
}
