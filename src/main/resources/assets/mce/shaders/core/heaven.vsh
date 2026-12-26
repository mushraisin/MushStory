#version 150

in vec3 Position;

uniform mat4 Back;

out vec3 way;

void main() {
    vec4 far = Back * vec4(Position.xy, 1.0, 1.0);
    way = far.xyz / far.w;
    gl_Position = vec4(Position.xy, 0.0, 1.0);
}
