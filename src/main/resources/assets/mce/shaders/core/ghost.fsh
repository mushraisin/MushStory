#version 150

// Somebody who takes no part in a scene: blue glass like the wings of the moth, thin at the feet.
#moj_import <mce:tone.glsl>

uniform sampler2D Sampler0;
uniform float Time;

in vec2 uv;
in float high;
in float facing;
in float day;
in float away;

out vec4 fragColor;

void main() {
    float near = smoothstep(0.9, 2.6, away); // right before the camera it melts, the scene is seen
    if (near < 0.02) discard;
    vec4 skin = texture(Sampler0, uv);
    if (skin.a < 0.1) discard;
    float tone = floor(dot(skin.rgb, vec3(0.3, 0.59, 0.11)) * 6.0 + 0.5) / 6.0;
    float rim = pow(1.0 - facing, 1.4);
    float step16 = floor(high * 16.0) / 16.0;
    float glint = max(0.0, sin(step16 * 2.6 - Time * 1.3) - 0.82) / 0.18;
    vec3 blue = mix(vec3(0.05, 0.22, 0.55), vec3(0.42, 0.82, 1.0), clamp(tone * 0.9 + rim * 0.55, 0.0, 1.0));
    blue += glint * vec3(0.06, 0.12, 0.14);
    float thick = 0.24 + 0.22 * tone + 0.34 * rim + 0.06 * glint;
    float feet = mix(0.25, 1.0, smoothstep(0.0, 0.8, step16));
    fragColor = vec4(blue * mix(0.5, 1.0, day), clamp(thick * feet, 0.0, 0.75) * near);
    fragColor.rgb = stored(held(fragColor.rgb));
}
