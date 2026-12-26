#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float Feet;

out vec2 uv;
out float high;
out float facing;
out float day;
out float away;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    uv = UV0;
    high = Position.y - Feet;
    away = length(Position);
    facing = abs(dot(normalize(Normal), normalize(Position)));
    vec3 light = texelFetch(Sampler2, UV2 / 16, 0).rgb;
    day = dot(light, vec3(0.3, 0.6, 0.1));
}
