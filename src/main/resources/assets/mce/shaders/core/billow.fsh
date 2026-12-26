#version 150

// Dust and smoke with an edge of dots (D162): where it gets thin, whole dots are missing instead of being half there.
#moj_import <mce:tone.glsl>

uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec4 vertexColor;
out vec4 fragColor;

const float DOTS = 128.0;

void main() {
    ivec2 at = ivec2(mod(floor(texCoord0 * DOTS), DOTS));
    vec4 c = texelFetch(Sampler0, at, 0);
    float grain = fract(sin(dot(vec2(at), vec2(12.9898, 78.233))) * 43758.5453);
    if (vertexColor.a < 1.02 - c.a * 0.86 + (grain - 0.5) * 0.16) discard;
    fragColor = vec4(c.rgb * vertexColor.rgb, 1.0);
    fragColor.rgb = stored(held(fragColor.rgb));
}
