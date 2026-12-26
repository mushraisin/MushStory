#version 150

#moj_import <light.glsl>
#moj_import <fog.glsl>

// A piece of the world that goes to pieces (D186). Every vertex knows its block; blocks go in lumps, each in its time.
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat, ProjMat;
uniform int FogShape;
uniform vec3 Size, Wind;
uniform float Apart, Time, Kind;

out float vertexDistance;
out vec4 vertexColor;
out vec2 uv;

float hash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

vec3 turn(vec3 v, vec3 axis, float a) {
    return v * cos(a) + cross(axis, v) * sin(a) + axis * dot(axis, v) * (1.0 - cos(a));
}

void main() {
    vec3 cell = vec3(UV1.x & 255, UV1.x >> 8 & 255, UV1.y & 255), mid = cell + 0.5, from = Position - mid, n = Normal;
    float own = float(UV1.y >> 8 & 255) / 255.0;
    if (Apart > 0.0) {
        // lumps of about three blocks with ragged sides
        vec3 lump = floor((cell + 1.6 * vec3(own, hash(cell + 3.0), hash(cell + 7.0))) / 3.0), heart = lump * 3.0 + 1.0;
        float r = hash(lump), high = clamp(heart.y / max(Size.y, 1.0), 0.0, 1.0);
        vec3 away = heart - vec3(Size.x * 0.5, Size.y * 0.25, Size.z * 0.5);
        float wait = Kind > 1.5 ? 0.25 * length(away) / length(Size) + 0.1 * r : Kind > 0.5 ? 0.35 * high + 0.3 * r : 0.45 * (1.0 - high) + 0.3 * r;
        float u = clamp((Apart - wait) / (1.0 - 0.75 + 0.05 + 0.15 * own), 0.0, 1.0);
        if (u > 0.0) {
            vec3 axis = normalize(vec3(r, hash(lump + 5.0), hash(lump + 9.0)) - 0.5 + 0.001);
            float spin = (r - 0.3) * 5.0, go = u * u;
            vec3 to = vec3(0.0);
            float size = 1.0, loose = smoothstep(0.25, 0.9, u);
            if (Kind > 1.5) {
                to = normalize(away + vec3(0.0, 1.5, 0.0)) * (14.0 + 26.0 * r) * (1.0 - (1.0 - u) * (1.0 - u)) - vec3(0.0, 26.0 * go, 0.0);
                size = 1.0 - smoothstep(0.75, 1.0, u);
            } else if (Kind > 0.5) {
                float ground = min(heart.y, 1.0 + 2.5 * r) - heart.y;
                to = vec3(away.x, 0.0, away.z) * 0.35 * u + vec3(0.0, max(ground, -(Size.y + 6.0) * go), 0.0);
                // it lies as it has come down
                spin *= min(1.0, 1.6 * u);
                loose *= 0.4;
            } else {
                float air = Time * 0.03 + r * 20.0;
                to = vec3(0.0, (16.0 + 22.0 * r) * go, 0.0) + Wind * (10.0 + 14.0 * own) * go * u
                    + vec3(sin(air), 0.6 * sin(air * 0.7), cos(air * 0.8)) * 0.7 * u;
                spin += Time * 0.004 * (r - 0.5) * u;
                size = 1.0 - smoothstep(0.7, 1.0, u);
            }
            // first the whole lump turns, then its blocks leave each other
            vec3 arm = turn(mid - heart, axis, spin * u);
            vec3 own3 = normalize(vec3(own, hash(cell + 13.0), hash(cell + 17.0)) - 0.5 + 0.001);
            from = turn(turn(from, own3, loose * 4.0 * (own - 0.3)), axis, spin * u) * size;
            n = turn(turn(n, own3, loose * 4.0 * (own - 0.3)), axis, spin * u);
            mid = heart + arm * (1.0 + 1.3 * loose) + to;
        }
    }
    vec3 at = mid + from;
    vec4 seen = ModelViewMat * vec4(at, 1.0);
    gl_Position = ProjMat * seen;
    vertexDistance = fog_distance(seen.xyz, FogShape);
    float shade = min(n.x * n.x * 0.6 + n.y * n.y * (3.0 + n.y) * 0.25 + n.z * n.z * 0.8, 1.0);
    vertexColor = vec4(Color.rgb * shade, 1.0) * minecraft_sample_lightmap(Sampler2, UV2);
    uv = UV0;
}
