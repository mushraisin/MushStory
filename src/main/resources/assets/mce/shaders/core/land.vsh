#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float Rise;

out vec3 place;
out vec4 color;
out vec3 normal;
out float warm;
out float up;

void main() {
    // the land comes up out of the mist in a wave that begins at the player
    float k = clamp((Rise - float(UV2.x)) / 26.0, 0.0, 1.0);
    up = k;
    k = 1.0 - pow(1.0 - k, 3.0) + sin(k * 3.14159) * 0.06;
    vec3 p = Position;
    if (Color.a > 0.3) p.y *= k;
    place = p;
    color = Color;
    normal = Normal;
    warm = float(UV2.y) / 200.0;
    gl_Position = ProjMat * ModelViewMat * vec4(p, 1.0);
}
