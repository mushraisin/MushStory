#version 150

#moj_import <mce:tone.glsl>

uniform sampler2D Sampler0; // the room behind it, as large as the screen
uniform vec2 Size;
uniform float Mirror;
uniform float Glass; // 0 clean, 1 old, 2 cracked

in vec2 texCoord0; // in blocks
in vec4 vertexColor; // the light that falls on it

out vec4 fragColor;

const float FRAME = 3.0; // so many dots of the glass are under the frame

float rough(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

const float RAYS = 7.0;

// Ray number i from where it was hit.
vec2 way(float i) {
    i = mod(i, RAYS);
    float a = (i + 0.9 * (rough(vec2(i, 5.0)) - 0.5) + 0.3) * 6.2831853 / RAYS;
    return vec2(cos(a), sin(a));
}

// How far from the middle a ring meets a ray.
float ring(float k, float i) {
    float r = rough(vec2(mod(i, RAYS), k * 3.0 + 1.0));
    return k < 0.5 ? 1.5 : k < 1.5 ? 5.0 + 3.0 * r : 14.0 + 7.0 * r;
}

float across(vec2 a, vec2 b) {
    return a.x * b.y - a.y * b.x;
}

// Whether the dot d is on the line through p along v, one dot wide.
bool on(vec2 d, vec2 p, vec2 v) {
    return abs(across(v, d - p)) < 0.5 * max(abs(v.x), abs(v.y));
}

// x, y: which shard a dot is in; z: it is on a crack.
vec3 shard(vec2 d) {
    float i = 0.0;
    for (float k = 0.0; k < RAYS; k += 1.0)
        if (across(way(k), d) >= 0.0 && across(way(k + 1.0), d) < 0.0) i = k;
    float r = 0.0;
    bool crack = false;
    for (float k = 0.0; k < 2.5; k += 1.0) {
        vec2 p = way(i) * ring(k, i), v = way(i + 1.0) * ring(k, i + 1.0) - p;
        // some pieces of a ring have not broken
        if (k > 0.5 && rough(vec2(i, 9.0 + k)) < 0.45) continue;
        if (on(d, p, v)) crack = true;
        if (across(v, d - p) < 0.0) r = k + 1.0;
    }
    if (on(d, vec2(0.0), way(i)) || on(d, vec2(0.0), way(i + 1.0))) crack = true;
    return vec3(r < 0.5 ? 0.0 : i, r, crack ? 1.0 : 0.0);
}

void main() {
    vec2 dot16 = floor(texCoord0 * 16.0);
    vec2 most = Size * 16.0;
    vec2 c = min(dot16, most - 1.0 - dot16) - FRAME;
    float edge = min(c.x, c.y);
    vec3 light = vertexColor.rgb;
    vec2 at = gl_FragCoord.xy;
    float line = 0.0;
    float rim = 0.0;
    float dull = 1.0;
    if (Glass > 1.5) {
        vec2 d = dot16 - floor(most * vec2(0.62, 0.64));
        vec3 mine = shard(d);
        vec2 screen = vec2(textureSize(Sampler0, 0));
        // each shard hangs a little askew
        at += (vec2(rough(mine.xy + 3.0), rough(mine.xy + 7.0)) - 0.5) * screen.y * 0.05;
        at = clamp(at, vec2(0.0), screen - 1.0);
        dull = 0.84 + 0.24 * rough(mine.xy + 11.0);
        line = length(d) < 1.2 ? 0.0 : mine.z;
        if (length(d) < 1.2) dull = 0.15; // a hole where it was hit
        rim = line < 0.5 ? shard(d + vec2(0.0, 1.0)).z : 0.0; // a thin shadow under each crack
    }
    vec3 seen = texelFetch(Sampler0, ivec2(at), 0).rgb * dull;
    if (Mirror > 0.5) {
        seen *= Glass > 0.5 ? vec3(0.86, 0.92, 0.94) : vec3(0.95, 0.98, 1.0);
        // the silver has gone dark at the rim, more in the corners
        float corner = 1.0 - (c.x + c.y) / 12.0;
        float much = max(corner * 0.65, edge < 1.0 ? 0.4 : edge < 2.0 ? 0.12 : 0.0);
        if (Glass > 0.5 && rough(dot16) < much) seen = seen * 0.42 + light * vec3(0.04, 0.034, 0.03);
    } else {
        seen *= Glass > 0.5 ? vec3(0.9, 0.95, 0.96) : vec3(0.97, 0.99, 1.0);
        float dust = Glass > 0.5 ? max(0.0, 1.0 - (c.x + c.y) / 9.0) : 0.0;
        if (rough(dot16) < dust * 0.9) seen = mix(seen, light * vec3(0.4, 0.39, 0.36), 0.35);
    }
    seen *= edge < 1.0 ? 0.7 : 1.0; // the shadow of the frame
    // two streaks, in whole dots
    float s = mod(dot16.x + dot16.y, 40.0);
    float streak = (s < 3.0 ? 0.05 : 0.0) + (s > 5.0 && s < 7.0 ? 0.035 : 0.0);
    seen += light * streak;
    seen *= 1.0 - 0.3 * rim;
    fragColor = vec4(mix(seen, seen * 0.6 + light * vec3(0.27, 0.3, 0.32), line), 1.0);
    fragColor.rgb = stored(held(fragColor.rgb));
}
