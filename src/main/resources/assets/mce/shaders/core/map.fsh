#version 150

uniform sampler2D Sampler0;
uniform float Clock;
uniform vec3 Middle;
uniform vec3 Sun;
uniform vec3 Day;
uniform vec3 Air;
uniform vec3 Moth;
uniform float Shine;
uniform vec3 Candle;
uniform vec3 Other;

in vec3 place;
in vec4 color;
in vec2 uv;
in vec3 normal;
in float warm;

out vec4 fragColor;

// a candle on the table; its light comes in steps, as large as a cell of the map
vec3 flame(vec3 at, float seed, vec3 n) {
    vec3 q = floor(place) + 0.5;
    vec3 way = at - q;
    float d = length(way) / (Middle.x * 0.22);
    float beat = 1.0 + 0.05 * sin(Clock * 7.0 + seed) + 0.04 * sin(Clock * 11.3 + seed * 2.0);
    return vec3(3.4, 1.75, 0.7) * beat * (0.45 + 0.55 * max(0.0, dot(n, normalize(way)))) / (1.0 + d * d * d * 2.0 + d);
}

// whole numbers go back, not nothing: Veil (it comes with Sable) cannot read a bare "return"
int paint() {
    vec3 base = color.rgb;
    if (uv.x >= 0.0) base *= texture(Sampler0, uv).rgb;
    if (dot(normal, normal) < 0.1) { // it gives light itself
        fragColor = vec4(base * color.a, 1.0);
        return 0;
    }
    vec3 n = normalize(normal);
    if (color.a < 0.99 && n.y > 0.5) { // water
        vec2 c = floor(place.xz);
        float w = sin(c.x * 0.7 + Clock * 1.3) * sin(c.y * 0.9 - Clock) + sin((c.x + c.y) * 0.35 + Clock * 0.8);
        base *= 1.0 + 0.07 * w;
    }
    vec3 light = Air + Day * max(0.0, dot(n, Sun));
    // one light over the table: the land grows darker away from where one looks
    float r = length((place - Moth).xz) / (Middle.x * 0.95);
    light *= 0.42 + 0.72 * exp(-r * r);
    light += vec3(1.25, 0.72, 0.32) * warm;
    light += flame(Candle, 0.0, n) + flame(Other, 2.1, n);
    vec3 way = Moth - place;
    float d = length(way) / 15.0;
    light += vec3(0.62, 0.86, 1.25) * Shine * (0.35 + 0.65 * max(0.0, dot(n, way / max(0.001, length(way))))) / (1.0 + d * d * d * 2.2 + d);
    // the table ends in the dark
    float far = max(0.0, length((place - Middle).xz) / Middle.x - 1.15);
    fragColor = vec4(base * light * exp(-far * 1.9), 1.0);
    return 0;
}

void main() {
    paint();
}
