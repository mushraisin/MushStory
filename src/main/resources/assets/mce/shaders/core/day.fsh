#version 150

// The sky of the whole game (D198). Part 0 the dome with sun, moon and stars; 1 the light of the sun on the land, laid on
// twice as strong as it is written, so a half leaves everything as it is; 2 haze and the clouds of blocks; 3 the glare.
#moj_import <mce:air.glsl>

in vec3 way;

uniform sampler2D Depth, Heaps, Ground, SunPic, MoonPic;
uniform mat4 Back;
// where the eye is over the ground; its height over the clouds; where it is over them
uniform vec3 Eye, Drift, SunAt, Shade, Bright, Dim, Beam;
uniform vec2 Phase, Spot;
uniform float Part, Much, Stars, Time, Far, Mist, Roof, Aspect;

out vec4 fragColor;

const float WIDE = 9.0, TALL = 5.0, SLAB = 45.0;

float h2(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

// square stars, each in its own piece of the sky
float star(vec3 d) {
    vec3 a = abs(d);
    float m = max(a.x, max(a.y, a.z));
    vec2 u = a.x == m ? d.yz / m + 3.0 * sign(d.x) : a.y == m ? d.xz / m + 9.0 * sign(d.y) : d.xy / m + 15.0 * sign(d.z);
    vec2 c = floor(u * 26.0), f = fract(u * 26.0);
    float r = h2(c);
    if (r < 0.76) return 0.0;
    vec2 at = 0.2 + 0.6 * vec2(h2(c + 3.0), h2(c + 7.0));
    float on = step(max(abs(f.x - at.x), abs(f.y - at.y)), r > 0.97 ? 0.085 : 0.05);
    return on * (0.35 + 0.65 * h2(c + 11.0)) * (0.8 + 0.2 * sin(Time * 0.08 + r * 900.0));
}

// a square picture of the game in the sky, as large as the game has it
vec3 hung(sampler2D pic, vec3 d, vec3 at, float half_, vec2 from, vec2 part) {
    float z = dot(d, at);
    if (z <= 0.0) return vec3(0.0);
    vec3 r = vec3(0.0, 0.0, 1.0), u = cross(at, r);
    vec2 q = vec2(dot(d, r), dot(d, u)) / z / half_;
    if (max(abs(q.x), abs(q.y)) >= 1.0) return vec3(0.0);
    vec2 size = vec2(textureSize(pic, 0));
    return texelFetch(pic, ivec2((from + (q * 0.5 + 0.5) * part) * size), 0).rgb;
}

// how much cloud there is over a square, from a picture that goes on without an end
vec2 heap(vec2 c) {
    vec4 t = texelFetch(Heaps, ivec2(c) & 511, 0);
    float much = (t.r * 65280.0 + t.g * 255.0) / 65535.0 - (0.79 - 0.46 * Clouds);
    if (much <= 0.0) return vec2(0.0);
    float deep = max(ceil(min(much * 24.0 + 1.6 * (t.b - 0.5), 4.0)), 1.0);
    return vec2(4.0 - deep, deep + ceil(min(much * 14.0, 3.0))) * TALL;
}

float ground(vec2 c) {
    vec4 t = texelFetch(Ground, ivec2(c) & 255, 0);
    return t.r * 65280.0 + t.g * 255.0 - 64.0;
}

// from the eye to what is seen there
vec3 seen(float depth) {
    vec2 uv = gl_FragCoord.xy / vec2(textureSize(Depth, 0));
    vec4 p = Back * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

void main() {
    vec3 d = normalize(way);
    if (Part < 0.5) {
        vec3 c = dome(d);
        float up = smoothstep(-0.02, 0.12, d.y);
        if (Stars > 0.0) c += vec3(0.85, 0.9, 1.0) * star(d) * Stars * smoothstep(0.02, 0.35, d.y);
        c += hung(SunPic, d, SunAt, 0.30, vec2(0.0), vec2(1.0)) * Bright * up * (1.0 - Mist);
        c += hung(MoonPic, d, -SunAt, 0.20, Phase, vec2(0.25, 0.5)) * up * (1.0 - Mist) * 0.95;
        c += (h2(gl_FragCoord.xy) - 0.5) / 255.0;
        fragColor = vec4(c, Much);
        return;
    }
    if (Part > 2.5) {
        vec2 size = vec2(textureSize(Depth, 0)), uv = gl_FragCoord.xy / size, to = Spot - uv;
        float sum = 0.0, k = h2(gl_FragCoord.xy) * 0.05;
        for (int i = 0; i < 20; i++) {
            vec2 p = uv + to * (float(i) * 0.05 + k);
            sum += step(1.0, texture(Depth, p).r) * step(abs(p.x - 0.5), 0.5) * step(abs(p.y - 0.5), 0.5);
        }
        vec2 q = to * vec2(Aspect, 1.0);
        float r = length(q), open = sum / 20.0;
        vec3 c = Beam * open * open * (0.20 * exp(-r * 2.6) + 0.16 * exp(-r * 11.0));
        // squares of light on the way through the middle of the picture, as a lens leaves them
        vec2 axis = (vec2(0.5) - Spot) * vec2(Aspect, 1.0), at = (uv - Spot) * vec2(Aspect, 1.0);
        float glass = smoothstep(0.75, 0.2, length(axis));
        for (int i = 0; i < 4; i++) {
            float f = float(i), wide = 0.022 + 0.016 * mod(f * 1.7, 2.3);
            vec2 b = abs(at - axis * (0.55 + 0.47 * f));
            float in_ = smoothstep(wide, wide - 0.004, max(b.x, b.y));
            c += mix(Beam, Beam.bgr, 0.25 * f) * in_ * glass * 0.05;
        }
        fragColor = vec4(c * Much, 0.0);
        return;
    }
    float depth = texelFetch(Depth, ivec2(gl_FragCoord.xy), 0).r;
    if (Part < 1.5) {
        if (depth >= 1.0) discard;
        vec3 to = seen(depth), n = cross(dFdx(to), dFdy(to));
        float far = length(to), near = smoothstep(118.0, 84.0, max(abs(to.x), abs(to.z)));
        n = length(n) < 1e-9 ? vec3(0.0, 1.0, 0.0) : normalize(n);
        if (dot(n, to) > 0.0) n = -n;
        vec3 l = SunAt.y > 0.0 ? SunAt : -SunAt, p = Eye + to + n * (0.04 + far * 0.0015);
        vec2 c = floor(p.xz), w = l.xz, s = sign(w), step_ = 1.0 / max(abs(w), vec2(1e-5));
        vec2 side = (s * (c - p.xz) + s * 0.5 + 0.5) * step_;
        float own = ground(c), y = p.y, dark = own > y + 0.02 ? 1.0 : 0.0;
        for (int i = 0; i < 64 && dark < 0.5 && y < Roof; i++) {
            float t = min(side.x, side.y);
            if (side.x < side.y) { side.x += step_.x; c.x += s.x; } else { side.y += step_.y; c.y += s.y; }
            y = p.y + l.y * t;
            if (max(abs(c.x - Eye.x), abs(c.y - Eye.z)) > 126.0) break;
            if (ground(c) > y + 0.02) dark = 1.0;
        }
        // deep under the ground there is no sun and nothing of this
        float open = 1.0 - smoothstep(9.0, 18.0, own - p.y);
        // the clouds go over the land with soft edges
        vec2 q = (Drift.xz + to.xz + l.xz / max(l.y, 0.15) * (15.0 - Drift.y - to.y)) / WIDE;
        vec2 f = fract(q - 0.5), b = floor(q - 0.5);
        f = f * f * (3.0 - 2.0 * f);
        vec4 e = min(vec4(heap(b).y, heap(b + vec2(1.0, 0.0)).y, heap(b + vec2(0.0, 1.0)).y, heap(b + 1.0).y) / 15.0, 1.0);
        float cloud = mix(mix(e.x, e.y, f.x), mix(e.z, e.w, f.x), f.y);
        float shade = max(dark * near, cloud * 0.55);
        vec3 k = mix(vec3(1.0), mix(Bright, Shade, shade), open * Much * smoothstep(1.0, 0.55, far / Far));
        fragColor = vec4(k * 0.5 + (h2(gl_FragCoord.xy) - 0.5) / 255.0, 1.0);
        return;
    }
    float stands = depth >= 1.0 ? 1e6 : length(seen(depth));
    vec4 over = vec4(0.0);
    if (Clouds > 0.0 && abs(d.y) > 0.012) {
        float t0 = -Drift.y / d.y, t1 = (SLAB - Drift.y) / d.y;
        if (t0 > t1) { float x = t0; t0 = t1; t1 = x; }
        t0 = max(t0, 0.0);
        if (t1 > 0.0 && t0 < min(1900.0, stands)) {
            float base = Drift.y + d.y * t0, t = 0.0;
            vec2 p = (Drift.xz + d.xz * t0) / WIDE, w = d.xz / WIDE;
            vec2 c = floor(p), s = sign(w), dt = 1.0 / max(abs(w), vec2(1e-6)), sd = (s * (c - p) + s * 0.5 + 0.5) * dt;
            vec3 n = vec3(0.0, -sign(d.y), 0.0);
            for (int i = 0; i < 80; i++) {
                float out_ = min(sd.x, sd.y), a = base + d.y * t, z = base + d.y * out_;
                vec2 h = heap(c);
                if (h.y > 0.0) {
                    float lo = h.x, hi = h.x + h.y, hit = -1.0;
                    if (a >= lo && a <= hi) hit = t;
                    else if (a < lo && z > lo) { hit = (lo - base) / d.y; n = vec3(0.0, -1.0, 0.0); }
                    else if (a > hi && z < hi) { hit = (hi - base) / d.y; n = vec3(0.0, 1.0, 0.0); }
                    if (hit >= 0.0) {
                        float far = t0 + hit, y = base + d.y * hit, thin = 1.0 - h.y / 35.0;
                        if (far > stands) break;
                        float g = pow(max(dot(d, SunAt), 0.0), 4.0);
                        float lit = n.y > 0.5 ? 1.0 : n.y < -0.5 ? 0.10 + 0.42 * thin : 0.52 + 0.30 * dot(n, SunAt) + 0.18 * (y - lo) / h.y;
                        vec3 col = mix(Dim, Cloud, clamp(lit + 0.05 * h2(c), 0.0, 1.0));
                        col += Glow * g * (n.y < -0.5 ? 0.10 + 0.26 * thin : 0.34);
                        float air = exp(-far * 0.0009), seen_ = 0.90 * smoothstep(1900.0, 600.0, far);
                        over = vec4(mix(dome(d), col, air), seen_ * smoothstep(0.0, 6.0, far));
                        break;
                    }
                }
                t = out_;
                if (sd.x < sd.y) { sd.x += dt.x; c.x += s.x; n = vec3(-s.x, 0.0, 0.0); }
                else { sd.y += dt.y; c.y += s.y; n = vec3(0.0, 0.0, -s.y); }
                if (t0 + t > t1) break;
            }
        }
    }
    if (depth < 1.0) { // what is far goes over into the sky behind it
        float x = stands / Far, haze = max(0.55 * (1.0 + Mist) * pow(min(x, 1.0), 3.0), smoothstep(0.80, 1.0, x));
        haze = min(haze, 1.0);
        over = vec4(mix(dome(d), over.rgb, over.a), over.a + haze * (1.0 - over.a));
    }
    if (over.a <= 0.0) discard;
    fragColor = vec4(over.rgb, over.a * Much);
}
