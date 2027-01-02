#version 150

// What closes in from the edges of the picture (D162). The alpha of the frame says how near it must be for a dot to be
// covered, so the edge creeps dot by dot and nothing is ever half there.
uniform sampler2D Sampler0;
uniform vec2 Size;   // of the window, in dots of the frame
uniform float Near;  // 0 nothing, 1 everything is covered
uniform float Kind;  // 0 rocks, 1 fire, 2 darkness
uniform float Clock;

in vec2 texCoord0;
in vec4 vertexColor;
out vec4 fragColor;

const vec2 FRAME = vec2(640.0, 360.0);

// The corners stay corners in a window of another shape; what is more in the middle is mirrored.
float place(float at, float size, float frame) {
    float half_ = frame * 0.5;
    if (at < half_) return at;
    if (at >= size - half_) return at - size + frame;
    float q = at - half_, m = size - frame;
    return half_ + min(min(q, m - q), half_ - 1.0);
}

vec4 dot_(vec2 at) {
    vec2 p = clamp(at, vec2(0.0), Size - 1.0);
    return texelFetch(Sampler0, ivec2(place(p.x, Size.x, FRAME.x), place(p.y, Size.y, FRAME.y)), 0);
}

float covered(vec2 at) {
    return step(dot_(at).a, Near);
}

float around(vec2 at, float r) {
    float d = r * 0.7071, m = 0.0;
    m = max(m, covered(at + vec2(r, 0.0)));
    m = max(m, covered(at - vec2(r, 0.0)));
    m = max(m, covered(at + vec2(0.0, r)));
    m = max(m, covered(at - vec2(0.0, r)));
    m = max(m, covered(at + vec2(d, d)));
    m = max(m, covered(at - vec2(d, d)));
    m = max(m, covered(at + vec2(d, -d)));
    return max(m, covered(at + vec2(-d, d)));
}

// whole numbers go back, not nothing: Veil (it comes with Sable) cannot read a bare "return"
int paint() {
    vec2 at = floor(texCoord0);
    vec4 c = dot_(at);
    if (c.a > Near) { // not covered: only the shadow or the heat of what is beside it
        float a = max(max(around(at, 1.0) * 0.75, around(at, 2.0) * 0.55), max(around(at, 4.0) * 0.38, around(at, 7.0) * 0.2));
        if (a <= 0.0) discard;
        vec3 tint = Kind < 0.5 ? vec3(0.0, 0.0, 0.008) : Kind < 1.5 ? vec3(0.62, 0.17, 0.04) : vec3(0.016, 0.008, 0.04);
        fragColor = vec4(tint, a) * vertexColor;
        return 0;
    }
    vec3 rgb = c.rgb;
    if (Kind > 0.5 && Kind < 1.5) { // it burns where it goes on
        float waves = 0.75 + 0.25 * sin(Clock * 9.0 + floor(at.x / 9.0) * 1.7 + floor(at.y / 7.0) * 2.3);
        float g = (Near - c.a) / waves;
        if (g < 0.006) rgb = vec3(1.0, 0.89, 0.55);
        else if (g < 0.013) rgb = vec3(0.97, 0.48, 0.12);
        else if (g < 0.021) rgb = vec3(0.78, 0.21, 0.055);
        else if (g < 0.030) rgb = vec3(0.47, 0.094, 0.04);
    } else {
        float inside = covered(at + vec2(1.0, 0.0)) * covered(at - vec2(1.0, 0.0)) * covered(at + vec2(0.0, 1.0))
                * covered(at - vec2(0.0, 1.0));
        rgb *= mix(0.35, 1.0, inside);
    }
    fragColor = vec4(rgb, 1.0) * vertexColor;
    return 0;
}

void main() {
    paint();
}
