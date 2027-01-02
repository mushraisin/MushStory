#version 150

#moj_import <mce:tone.glsl>

uniform sampler2D Sampler0; // what the camera sees
uniform float Look; // 0 grey, 1 green, 2 colours
uniform float Snow; // how much is only noise
uniform float Clock;

in vec2 texCoord0;
in vec4 vertexColor; // how bright the screen is

out vec4 fragColor;

const vec2 DOTS = vec2(192.0, 144.0);

float rough(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

void main() {
    vec2 dot1 = floor(texCoord0 * DOTS);
    float beat = floor(Clock * 15.0);
    // a band goes up over it and pulls the lines aside; now and then a line jumps
    float band = smoothstep(0.1, 0.0, abs(fract(Clock * 0.11) * 1.3 - 0.15 - texCoord0.y));
    float aside = band * 3.0 + (rough(vec2(mod(beat, 97.0), dot1.y)) > 0.995 ? 4.0 : 0.0) + Snow * 14.0 * (rough(vec2(dot1.y, mod(beat, 97.0))) - 0.5);
    vec2 at = clamp(dot1 + vec2(floor(aside), 0.0), vec2(0.0), DOTS - 1.0);
    vec3 c = texelFetch(Sampler0, ivec2(at), 0).rgb;
    // such a camera sees more in the dark than eyes do
    float mean = 0.0; // and opens as wide as the whole picture needs
    for (int i = 0; i < 48; i++) mean += dot(texelFetch(Sampler0, ivec2(12 + i % 8 * 24, 12 + i / 8 * 24), 0).rgb, vec3(0.3, 0.59, 0.11));
    c = pow(c * clamp(0.2 / max(mean / 48.0, 1e-3), 0.8, 7.0), vec3(0.7)) * 1.06;
    float g = dot(c, vec3(0.3, 0.59, 0.11));
    if (Look < 0.5) c = g * vec3(0.84, 0.92, 0.96);
    else if (Look < 1.5) c = g * vec3(0.42, 1.0, 0.5) + vec3(0.0, 0.03, 0.0);
    else c = mix(vec3(g), c, 0.72);
    float n = rough(dot1 + mod(beat, 97.0) * 7.0);
    c += (n - 0.5) * (0.05 + 0.12 * band);
    c = mix(c, vec3(0.72, 0.76, 0.8) * (0.15 + 0.7 * step(0.5, rough(floor(dot1 / vec2(2.0, 1.0)) + mod(beat, 97.0) * 3.0))), Snow * (0.75 + 0.25 * n));
    c *= mod(dot1.y, 2.0) < 0.5 ? 0.9 : 1.0;
    vec2 m = texCoord0 * 2.0 - 1.0;
    c *= 1.0 - 0.34 * dot(m * m, m * m) * 0.5;
    c = clamp(c, 0.0, 0.94) * vertexColor.rgb;
    // the corners of the glass are round, in whole dots
    vec2 k = min(dot1, DOTS - 1.0 - dot1);
    if (k.x + k.y < 5.0) c = vec3(0.01);
    fragColor = vec4(stored(held(c)), 128.0 / 255.0); // a sign for light_lay: it shines itself, lamps do not fall on it
}
