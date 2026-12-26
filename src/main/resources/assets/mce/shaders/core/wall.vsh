#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 place;
out vec4 color;
out vec2 uv;
out vec3 normal;
flat out float when;

void main() {
    place = Position;
    color = Color;
    uv = UV0;
    normal = Normal;
    when = float(UV2.x);
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
