// The colour of the air of a scene in every direction (D193). Its sky is painted with it, and what stands far away goes over into it.
uniform vec3 Low, Middle, High, Glow, GlowAt, Cloud;
uniform float Clouds;

vec3 dome(vec3 d) {
    float e = clamp(d.y, 0.0, 1.0);
    vec3 c = e < 0.28 ? mix(Low, Middle, smoothstep(0.0, 0.28, e)) : mix(Middle, High, smoothstep(0.28, 1.0, e));
    float g = max(dot(d, GlowAt), 0.0);
    return c + Glow * (pow(g, 7.0) * 0.30 + pow(g, 60.0) * 0.16) * smoothstep(-0.25, 0.05, d.y);
}
