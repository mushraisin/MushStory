#version 150

// The colours of the whole picture (D213): how bright, how deep, how warm, and what colour is in its dark and light parts.
in vec3 way;

uniform sampler2D Picture;
uniform vec3 Dark, Light;
uniform float Bright, Contrast, Colour, Warm, Lift, Rim, Much;

out vec4 fragColor;

float light(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

void main() {
    vec2 uv = gl_FragCoord.xy / vec2(textureSize(Picture, 0));
    vec3 was = texelFetch(Picture, ivec2(gl_FragCoord.xy), 0).rgb;
    vec3 c = pow(was, vec3(exp2(-Bright)));
    c *= vec3(1.0 + 0.10 * Warm, 1.0 + 0.01 * Warm, 1.0 - 0.12 * Warm);
    // darker below, lighter above; white itself is only come near to, so nothing burns out
    vec3 deep = c * c * (3.0 - 2.0 * c);
    c = max(mix(c, deep, Contrast), 0.0);
    c = mix(c, 0.86 + 0.215 * (1.0 - exp(-(c - 0.86) / 0.14)), step(0.86, c));
    float l = clamp(light(c), 0.0, 1.0);
    c *= mix(Dark, Light, smoothstep(0.0, 0.75, l));
    // pale colours gain more than rich ones
    float rich = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
    c = mix(vec3(light(c)), c, 1.0 + Colour * (Colour > 0.0 ? 1.0 - 0.6 * rich : 1.0));
    c = Lift * vec3(0.9, 0.95, 1.1) + c * (1.0 - Lift);
    vec2 q = uv - 0.5;
    c *= 1.0 - Rim * smoothstep(0.35, 0.95, length(q) * 1.414);
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    fragColor = vec4(mix(was, clamp(c, 0.0, 1.0), Much) + grain / 255.0, 1.0);
}
