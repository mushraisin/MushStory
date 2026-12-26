#version 150

// Skills as a window or a jug: its light breathes, and a glint goes over the glass. Panes with a memory are a little clear.
uniform sampler2D Sampler0;
uniform vec2 Size;
uniform float Shine;
uniform float Sweep;
uniform float Shown;

in vec2 texCoord0;
out vec4 fragColor;

void main() {
    vec4 c = texture(Sampler0, texCoord0);
    if (c.a < 0.1) discard;
    vec2 p = floor(texCoord0 * Size);
    float glint = max(0.0, 1.0 - abs(p.x * 0.9 + p.y * 0.5 - Sweep) / 9.0);
    float lit = c.a < 0.99 ? 1.0 : 0.0;
    fragColor = vec4(c.rgb * mix(1.0, Shine, lit) + ceil(glint * 2.0) / 2.0 * mix(0.05, 0.13, lit), Shown);
}
