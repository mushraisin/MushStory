#version 150

#moj_import <fog.glsl>
#moj_import <mce:tone.glsl>

in float vertexDistance;
in vec4 vertexColor;
in vec2 uv;

uniform sampler2D Sampler0;
uniform vec4 ColorModulator, FogColor;
uniform float FogStart, FogEnd;

out vec4 fragColor;

void main() {
    vec4 c = texture(Sampler0, uv);
    if (c.a < 0.1) discard;
    fragColor = linear_fog(c * vertexColor * ColorModulator, vertexDistance, FogStart, FogEnd, FogColor);
    fragColor.rgb = stored(held(fragColor.rgb));
}
