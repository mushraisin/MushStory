#version 150

#moj_import <light.glsl>
#moj_import <fog.glsl>

// The ground in a ring that runs (D280). Every vertex knows its block; what has not risen is not drawn, the world has it.
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat, ProjMat;
uniform int FogShape;
uniform vec3 Middle;
uniform float Front, Height, Radius, Inward;

out float vertexDistance;
out vec4 vertexColor;
out vec2 uv;

const float WIDE = 6.0;

void main() {
    vec3 cell = vec3(UV1.x & 255, UV1.x >> 8 & 255, UV1.y & 255), mid = cell + 0.5;
    float own = float(UV1.y >> 8 & 255) / 255.0;
    vec2 out2 = mid.xz - Middle.xz;
    float far = length(out2), part = (Inward > 0.5 ? far - Front : Front - far) / WIDE;
    float s = part <= 0.0 || part >= 1.0 || far > Radius ? 0.0 : sin(3.14159265 * part);
    float weight = 1.0 - 0.6 * far / Radius, lift = s * s * weight * Height * (0.88 + 0.24 * own);
    vec3 from = (Position - mid) * 1.003, n = Normal;
    // it leans the way the wave goes
    vec2 way = far < 0.01 ? vec2(1.0, 0.0) : out2 / far;
    float lean = cos(3.14159265 * part) * s * 0.5 * min(Height, 1.5) * weight * (Inward > 0.5 ? -1.0 : 1.0);
    vec3 axis = vec3(way.y, 0.0, -way.x);
    from = from * cos(lean) + cross(axis, from) * sin(lean) + axis * dot(axis, from) * (1.0 - cos(lean));
    n = n * cos(lean) + cross(axis, n) * sin(lean) + axis * dot(axis, n) * (1.0 - cos(lean));
    vec4 seen = ModelViewMat * vec4(mid + from + vec3(0.0, lift, 0.0), 1.0);
    gl_Position = lift < 0.03 ? vec4(0.0, 0.0, 2.0, 1.0) : ProjMat * seen;
    vertexDistance = fog_distance(seen.xyz, FogShape);
    float shade = min(n.x * n.x * 0.6 + n.y * n.y * (3.0 + n.y) * 0.25 + n.z * n.z * 0.8, 1.0);
    vertexColor = vec4(Color.rgb * shade, 1.0) * minecraft_sample_lightmap(Sampler2, UV2);
    uv = UV0;
}
