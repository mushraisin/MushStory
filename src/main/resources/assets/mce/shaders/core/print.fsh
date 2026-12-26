#version 150

// A picture comes out on paper: what is dark in it first.
uniform sampler2D Sampler0;
uniform float Done;
uniform vec3 Paper;

in vec2 texCoord0;
in vec4 vertexColor;
out vec4 fragColor;

void main() {
    vec3 c = texture(Sampler0, texCoord0).rgb;
    float light = dot(c, vec3(0.3, 0.55, 0.15));
    float k = smoothstep(light * 0.62, light * 0.62 + 0.38, Done);
    vec3 grey = vec3(light) * vec3(0.92, 0.72, 0.6);
    vec3 out1 = mix(grey, c, smoothstep(0.55, 1.0, Done));
    fragColor = vec4(mix(Paper, out1, k) * vertexColor.rgb, vertexColor.a);
}
