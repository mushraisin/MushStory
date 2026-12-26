#version 150

// Part 0 takes the picture of a shader pack as the screen will show it, so that a sky can be painted on it like on any
// other; part 1 puts it back where nothing of the world stands; part 2 takes all of it, the world too (D193).

#moj_import <mce:tone.glsl>

uniform sampler2D From, Depth;
uniform float Part;

in vec3 way;
out vec4 fragColor;

void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    if (Part < 1.5 && texelFetch(Depth, at, 0).r < 1.0) discard;
    vec3 c = texelFetch(From, at, 0).rgb;
    fragColor = vec4(Part > 0.5 && Part < 1.5 ? stored(held(c)) : shown(c), 1.0);
}
