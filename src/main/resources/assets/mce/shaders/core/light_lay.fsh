#version 150

// Lays the light of all lamps over the world (D76, D174). It was counted for every second pixel each way, and 16 of them looked elsewhere each, so
// here just 16 are put together, but only over what lies on the same face.

#moj_import <mce:tone.glsl>

uniform sampler2D Picture;
uniform sampler2D Depth;
uniform sampler2D Falls;
uniform sampler2D Air;
uniform mat4 Back;
uniform float Clock;
uniform float Calm;        // how much less is given to what is bright already

const float KNEE = 0.62;

in vec2 place;

out vec4 fragColor;

vec3 Eye;                  // where all looks begin: while walking the view sways, so it is not at zero

vec3 eye() {
    vec4 p = Back * vec4(0.0, 0.0, 1.0, 0.0);
    return p.xyz / p.w;
}

vec3 point(vec2 at, float depth) {
    vec4 p = Back * vec4(at, depth * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

// whole numbers go back, not nothing: Veil (it comes with Sable) cannot read a bare "return"
int paint() {
    Eye = eye();
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    float depth = texelFetch(Depth, pixel, 0).r;
    vec3 p = point(place, depth);
    vec3 n = cross(dFdx(p), dFdy(p));
    n /= max(length(n), 1e-9);
    float far = depth < 1.0 ? length(p - Eye) : 1e4;

    vec2 at = gl_FragCoord.xy * 0.5 - 0.5;
    // the lower left pixel of four stands for all of them
    ivec2 first = ivec2(floor(at)), most = textureSize(Falls, 0) - 1;
    vec3 falls = vec3(0.0), air = vec3(0.0), any_ = vec3(0.0);
    float open_ = 0.0, all = 0.0, allAir = 0.0, allAny = 0.0;
    for (int y = -2; y <= 3; y++)
        for (int x = -2; x <= 3; x++) {
            ivec2 c = clamp(first + ivec2(x, y), ivec2(0), most), c2 = min(c * 2, textureSize(Depth, 0) - 1);
            vec2 off = abs(vec2(first + ivec2(x, y)) - at);
            float w = clamp(2.5 - off.x, 0.0, 1.0) * clamp(2.5 - off.y, 0.0, 1.0);
            if (w <= 0.0) continue;
            float deep = texelFetch(Depth, c2, 0).r;
            vec3 q = point((vec2(c2) + 0.5) / vec2(textureSize(Depth, 0)) * 2.0 - 1.0, deep), a = texelFetch(Air, c, 0).rgb;
            float there = deep < 1.0 ? length(q - Eye) : 1e4;
            any_ += a * w;
            allAny += w;
            float same = w * max(1e-3, 1.0 - abs(there - far) / (0.4 + 0.15 * far));
            air += a * same;
            allAir += same;
            if (deep >= 1.0 || depth >= 1.0) continue;
            w *= max(0.0, 1.0 - abs(dot(n, q - p)) / (0.05 + 0.006 * far));
            falls += texelFetch(Falls, c, 0).rgb * w;
            open_ += texelFetch(Air, c, 0).a * w;
            all += w;
        }
    falls = all > 1e-3 ? falls / all : vec3(0.0);
    falls *= all > 1e-3 ? open_ / all : 1.0;
    air = allAir > 1e-4 ? air / allAir : any_ / max(allAny, 1e-4);

    if (max(abs(falls.r) + abs(falls.g) + abs(falls.b), max(air.r, max(air.g, air.b))) < 5e-4) discard;

    vec4 there_ = texelFetch(Picture, pixel, 0);
    vec3 was = there_.rgb, base = was;
    if (abs(there_.a - 128.0 / 255.0) < 0.003) falls = vec3(0.0); // a screen shines itself
    float bright = max(base.r, max(base.g, base.b));
    base *= 1.0 + min(falls, 0.0) * min(base.r, min(base.g, base.b)) / max(bright, 1e-3); // the metal of a lantern, not its flame
    // what is bright already hardly becomes brighter; a coloured lamp on a thing of another colour still shows a little
    vec3 thing = mix(base, vec3(dot(base, vec3(0.3, 0.59, 0.11))), 0.1) + 0.002;
    vec3 lit = base + thing * max(falls, 0.0) * pow(1.0 - bright, Calm);
    // very bright colours come near to white evenly, else one of three is full before the others and the hue is lost
    float high = max(lit.r, max(lit.g, lit.b));
    if (high > KNEE) lit *= (KNEE + (1.0 - KNEE) * (1.0 - exp(-(high - KNEE) / (1.0 - KNEE)))) / high;
    lit = max(lit, base);
    lit += air * (1.0 - 0.6 * max(lit.r, max(lit.g, lit.b)));
    if (Tone.x > 0.0) { // a pack goes on with it: only what the lamps have changed is added, so nothing else gets duller
        fragColor = vec4(stored(lit) - stored(was), 1.0);
        return 0;
    }
    // a little grain, else soft light shows steps
    float fine = fract(sin(dot(gl_FragCoord.xy + Clock, vec2(12.9898, 78.233))) * 43758.5453);
    fragColor = vec4(lit + (fine - 0.5) / 255.0, 1.0);
    return 0;
}

void main() {
    paint();
}
