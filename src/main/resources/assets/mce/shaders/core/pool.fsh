#version 150

// Still water (D141). It gives back the finished picture: the look is followed after it has turned at the water.
uniform sampler2D Picture;
uniform sampler2D Depth;
uniform sampler2D Mirror;  // what is drawn after the water, upside down
uniform mat4 There;    // from a place, seen from the camera, to the screen
uniform mat4 Back;
uniform vec3 From;     // the middle of the place, seen from the camera
uniform float Time;
uniform float Shown;
uniform sampler2D Stain;   // coloured glass, and the lamp before it
uniform sampler2D Deep;    // the dark behind everything
uniform mat4 Pane;
uniform vec3 Lamp;

const vec3 Tint = vec3(0.44, 0.65, 0.94);
uniform vec4 Ring0;    // x, z, how old, how strong
uniform vec4 Ring1;
uniform vec4 Ring2;
uniform vec4 Ring3;

in vec3 place;

out vec4 fragColor;

vec3 seen(vec2 uv) {
    vec4 p = Back * vec4(uv * 2.0 - 1.0, texelFetch(Depth, ivec2(uv * vec2(textureSize(Depth, 0))), 0).r * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

vec3 onScreen(vec3 p) {
    vec4 c = There * vec4(p, 1.0);
    return vec3(c.xy / c.w * 0.5 + 0.5, c.w);
}

vec2 ring(vec2 at, vec4 r) {
    if (r.w <= 0.0) return vec2(0.0);
    vec2 way = at - r.xy;
    float d = length(way), off = d - r.z * 0.55;
    float wave = sin(off * 38.0) * exp(-off * off * 60.0) * r.w * exp(-r.z * 0.9);
    return way / max(d, 0.05) * wave;
}

// what the glass throws on the water there
vec3 thrown(vec3 p) {
    vec3 a = (Pane * vec4(p, 1.0)).xyz, b = (Pane * vec4(Lamp, 1.0)).xyz;
    float t = a.z / (a.z - b.z);
    if (a.z * b.z >= 0.0) return vec3(0.0);
    vec2 uv = mix(a.xy, b.xy, t);
    if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) return vec3(0.0);
    float d = length(p - Lamp);
    vec3 sum = texture(Stain, uv).rgb * 2.0; // soft at its edges: it has come a long way
    for (int i = 0; i < 8; i++) {
        float a = float(i) * 0.785;
        sum += texture(Stain, uv + vec2(cos(a), sin(a)) * (i % 2 == 0 ? 0.012 : 0.024)).rgb;
    }
    return sum * 0.1 / (1.0 + d * d * 0.05);
}

void main() {
    // it is made of dots as large as those of the blocks
    vec3 at = place - From;
    vec2 dot_ = (floor(at.xz * 16.0) + 0.5) / 16.0;
    vec2 slope = 0.010 * vec2(sin(dot_.x * 5.1 + Time * 0.7) + sin(dot_.y * 8.3 - Time * 0.9), sin(dot_.y * 6.7 + Time * 0.6) + sin(dot_.x * 9.1 + Time * 0.8));
    slope += 0.11 * (ring(dot_, Ring0) + ring(dot_, Ring1) + ring(dot_, Ring2) + ring(dot_, Ring3));
    vec3 n = normalize(vec3(-slope.x, 1.0, -slope.y));
    vec3 p = vec3(dot_.x + From.x, place.y, dot_.y + From.z), look = normalize(place);
    p = mix(place, p, 0.5);

    // what is under it
    vec2 here = onScreen(place).xy;
    vec2 bent = here + slope * vec2(0.35, 0.5);
    if (length(seen(bent)) < length(place)) bent = here;
    vec3 under = texture(Picture, bent).rgb;
    float deep = length(seen(here)) - length(place);
    under = under * vec3(0.42, 0.52, 0.66) + Tint * 0.010;

    // what it gives back
    vec3 way = reflect(look, n);
    vec2 up = onScreen(place + way * 30.0).xy;
    vec3 back = mix(texture(Deep, clamp(up, 0.002, 0.998)).rgb, vec3(0.008, 0.014, 0.034), smoothstep(0.8, 1.0, up.y));
    float hit = 0.0, step_ = 0.05, t = 0.02;
    for (int i = 0; i < 60; i++) {
        t += step_;
        step_ *= 1.04;
        vec3 q = p + way * t, s = onScreen(q);
        if (s.z <= 0.05 || any(lessThan(s.xy, vec2(0.0))) || any(greaterThan(s.xy, vec2(1.0)))) break;
        float behind = length(q) - length(seen(s.xy));
        if (behind > 0.0 && behind < 0.04 + step_ * 1.2) {
            float a = t - step_, b = t;
            for (int k = 0; k < 5; k++) {
                float m = (a + b) * 0.5;
                vec3 w = p + way * m;
                if (length(w) > length(seen(onScreen(w).xy))) b = m; else a = m;
            }
            vec2 found = onScreen(p + way * b).xy;
            vec2 edge = smoothstep(vec2(0.0), vec2(0.06), found) * smoothstep(vec2(0.0), vec2(0.06), 1.0 - found);
            hit = edge.x * edge.y;
            back = mix(back, texture(Picture, found).rgb, hit);
            break;
        }
    }
    vec4 own = texture(Mirror, here + slope * vec2(0.5, 0.9));
    back = mix(back, own.rgb / max(own.a, 0.01), own.a);
    hit = max(hit, own.a);
    float facing = clamp(-dot(look, n), 0.0, 1.0);
    float much = clamp(0.30 + 0.85 * pow(1.0 - facing, 2.2), 0.0, 0.92);
    vec3 c = mix(under, back * vec3(0.86, 0.94, 1.05), much);
    // where something comes out of it there is a light line, one dot wide
    c += Tint * (deep > 0.0 && deep < 0.05 ? 0.10 : 0.0);
    c += Tint * 0.35 * max(0.0, dot(slope, vec2(-0.6, -0.8)));
    float net = sin(dot_.x * 7.0 + 2.0 * sin(dot_.y * 5.0 + Time * 0.5)) * sin(dot_.y * 9.0 + 2.0 * sin(dot_.x * 4.0 - Time * 0.4));
    c += thrown(p + vec3(slope.x, 0.0, slope.y) * 1.6) * (0.66 + 0.55 * smoothstep(0.35, 0.95, abs(net)) + 2.2 * max(0.0, slope.x + slope.y));
    // far off it is lost in the mist
    c = mix(c, texture(Deep, here).rgb, smoothstep(5.0, 17.0, length(place)));
    fragColor = vec4(c, Shown);
}
