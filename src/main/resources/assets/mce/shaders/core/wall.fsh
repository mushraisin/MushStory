#version 150

// A wall of blocks in the dark. Sampler1 has for each block: how far it stands out, how much light letters near it
// give, and when they begin to.
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform vec2 Size;
uniform float Top;
uniform float Time;
uniform float Shown;
uniform float Bare;
uniform vec3 Air;
uniform vec4 Moth;
uniform vec4 Shines;
uniform vec4 Lamp0;
uniform vec4 Lamp1;
uniform vec4 Lamp2;
uniform vec4 Lamp3;

in vec3 place;
in vec4 color;
in vec2 uv;
in vec3 normal;
flat in float when;

out vec4 fragColor;

float high(vec2 at) {
    return texture(Sampler1, (floor(at) + 0.5) / Size).r * 31.875 - 4.0;
}

// what stands out keeps the light from what is behind it
float open(vec3 p, vec3 light) {
    vec3 way = light - p;
    if (way.z <= 0.0) return 0.0;
    float end = clamp((Top - p.z) / way.z, 0.0, 1.0);
    int n = int(min(44.0, length(way.xy) * end * 3.0 + 2.0));
    for (int i = 0; i < n; i++) {
        vec3 at = p + way * end * (float(i) + 0.5) / float(n);
        float h = high(at.xy);
        if (h > at.z + 0.07 && h < 8.0) return 0.0;
    }
    return 1.0;
}

vec3 lamp(vec3 p, vec3 n, vec4 l, vec3 tone, float wide) {
    if (l.w <= 0.0) return vec3(0.0);
    vec3 way = l.xyz - p;
    float d = length(way), far = d / wide;
    float much = l.w / (1.0 + far * far + far * far * far * far * 0.12);
    if (much < 0.004) return vec3(0.0);
    float turned = max(0.0, dot(n, way / d));
    return tone * much * (0.12 + 0.88 * turned * open(p + n * 0.04, l.xyz));
}

// whole numbers go back, not nothing: Veil (it comes with Sable) cannot read a bare "return"
int paint() {
    vec4 tex = texture(Sampler0, uv);
    if (tex.a < 0.1) discard;
    if (Bare > 0.5) {
        vec2 at = floor(place.xy - normal.xy * 0.5);
        float some = fract(sin(dot(at, vec2(12.9898, 78.233))) * 43758.5453);
        if (Time < when + some * 5.0 || Shines.a < some) discard;
    }
    vec3 base = tex.rgb * color.rgb;
    vec3 n = normalize(normal);
    // light falls by the pixels of the blocks
    vec3 p = mix((floor(place * 16.0) + 0.5) / 16.0, place, abs(n));

    float close = 0.0;
    if (n.z > 0.5) {
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.7854;
            vec2 o = vec2(cos(a), sin(a));
            close += clamp(high(p.xy + o * 0.45) - p.z, 0.0, 1.0) + 0.6 * clamp(high(p.xy + o * 1.1) - p.z, 0.0, 1.0);
        }
    } else close = 3.0 * clamp(1.0 - (place.z - high(place.xy + n.xy * 0.5)), 0.0, 1.0);
    float shade = 1.0 - min(0.72, close * 0.085);

    if (Shown >= 0.0) { // a picture: it wakes in the light of the moth
        vec3 l = Air + lamp(p, n, Moth, vec3(0.70, 0.88, 1.15), 19.0) * 0.35;
        float grey = dot(base, vec3(0.3, 0.59, 0.11));
        base = mix(vec3(grey) * vec3(0.75, 0.9, 1.25), base, clamp(Shown * 1.2, 0.0, 1.0));
        fragColor = vec4(base * (l * shade + Shown), 1.0);
        return 0;
    }
    vec3 light = Air * (0.7 + 0.3 * n.y + 0.3 * n.z);
    light += lamp(p, n, Moth, vec3(0.70, 0.88, 1.15), 19.0);
    vec3 warm = vec3(1.3, 0.8, 0.4);
    light += lamp(p, n, Lamp0, warm, 15.0) + lamp(p, n, Lamp1, warm, 15.0);
    light += lamp(p, n, Lamp2, warm, 15.0) + lamp(p, n, Lamp3, warm, 15.0);

    vec4 near = texture(Sampler1, p.xy / Size);
    float glows = near.g * clamp((Time - (near.b + near.a * 256.0) * 255.0) / 14.0, 0.0, 1.0);
    light += Shines.rgb * glows * Shines.a * 0.9;
    light *= shade;

    if (color.a < 0.75) { // a letter
        float age = Time - when;
        float on = clamp(age / 6.0, 0.0, 1.0);
        float flash = on * exp(-max(0.0, age - 4.0) * 0.07);
        float face = n.z > 0.5 ? 1.0 : 0.42;
        light += (vec3(0.95) * on + (Shines.rgb * 0.9 + 0.35) * flash) * face * Shines.a;
    }
    fragColor = vec4(base * light, 1.0);
    return 0;
}

void main() {
    paint();
}
