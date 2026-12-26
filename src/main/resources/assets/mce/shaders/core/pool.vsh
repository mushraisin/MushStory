#version 150

in vec3 Position;

uniform mat4 There;

out vec3 place;

void main() {
    place = Position;
    gl_Position = There * vec4(Position, 1.0);
}
