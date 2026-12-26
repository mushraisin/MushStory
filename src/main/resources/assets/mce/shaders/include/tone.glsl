// Colours as the screen shows them, and as a shader pack keeps them until its last passes (D193).
// Tone.x is how much brighter the pack makes its picture, y the power it is stored with; x is 0 without a pack.
uniform vec2 Tone;

vec3 stored(vec3 shown) {
    if (Tone.x <= 0.0) return shown;
    vec3 y = pow(clamp(shown, 0.0, 0.998), vec3(2.2));
    return pow(y / sqrt(1.0 - y * y) / Tone.x, vec3(1.0 / Tone.y));
}

vec3 shown(vec3 kept) {
    if (Tone.x <= 0.0) return kept;
    vec3 x = pow(max(kept, 0.0), vec3(Tone.y)) * Tone.x;
    return pow(x / sqrt(1.0 + x * x), vec3(1.0 / 2.2));
}

// What is painted for the screen has no light above white: near it a pack would make a lamp of it, each colour for itself.
vec3 held(vec3 c) {
    float m = max(c.r, max(c.g, c.b));
    return Tone.x > 0.0 && m > 0.92 ? c * (0.92 + 0.05 * (1.0 - exp((0.92 - m) * 4.0))) / m : c;
}
