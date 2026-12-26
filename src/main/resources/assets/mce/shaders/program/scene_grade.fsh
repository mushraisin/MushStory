#version 150

// Up to four looks one over another (D60). First they bend where the picture is taken from, then they colour it.
uniform sampler2D DiffuseSampler;
uniform vec2 InSize;
uniform float Clock;
uniform float Look0, Look1, Look2, Look3;
uniform float Amount0, Amount1, Amount2, Amount3;
uniform float Red0, Red1, Red2, Red3;
uniform float Green0, Green1, Green2, Green3;
uniform float Blue0, Blue1, Blue2, Blue3;

in vec2 texCoord;
out vec4 fragColor;

const float TAU = 6.2831853;

float light(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

float edge(float from, float to) {
    vec2 p = texCoord - 0.5;
    return smoothstep(from, to, length(p) * 1.414);
}

float noise(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

vec3 at(vec2 uv) {
    return texture(DiffuseSampler, clamp(uv, vec2(0.001), vec2(0.999))).rgb;
}

vec3 glow(vec2 uv) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 16; i++) {
        float a = float(i) * 2.39996323, r = sqrt(float(i + 1) / 16.0) * InSize.y / 45.0;
        vec3 c = at(uv + vec2(cos(a), sin(a)) * r / InSize);
        sum += c * smoothstep(0.35, 0.95, light(c));
    }
    return sum / 16.0;
}

/** How sharp the change of light is here: the lines of a drawing. */
float line(vec2 uv, float wide) {
    vec2 d = wide * max(1.0, InSize.y / 720.0) / InSize;
    float x = light(at(uv + vec2(d.x, 0.0))) - light(at(uv - vec2(d.x, 0.0)));
    float y = light(at(uv + vec2(0.0, d.y))) - light(at(uv - vec2(0.0, d.y)));
    return length(vec2(x, y));
}

vec2 bend(int look, float k, vec2 uv) {
    if (look == 16) { // vhs
        float row = floor(uv.y * 240.0), beat = floor(Clock * 12.0);
        float torn = step(0.985, noise(vec2(row * 0.13, beat)));
        uv.x += k * (0.0012 * (noise(vec2(row, beat)) - 0.5) + 0.02 * torn * (noise(vec2(beat, row)) - 0.5));
    } else if (look == 17) { // pixels
        float size = mix(1.0, InSize.y / 108.0, k);
        uv = (floor(uv * InSize / size) + 0.5) * size / InSize;
    } else if (look == 18) { // drunk
        uv = (uv - 0.5) * (1.0 - 0.05 * k) + 0.5;
        uv += k * 0.02 * vec2(sin(uv.y * 5.0 + Clock * 1.3), cos(uv.x * 4.0 + Clock * 1.1));
    } else if (look == 19) { // underwater
        uv = (uv - 0.5) * (1.0 - 0.02 * k) + 0.5;
        uv += k * 0.006 * vec2(sin(uv.y * 22.0 + Clock * 1.9), cos(uv.x * 17.0 + Clock * 1.6));
    } else if (look == 23) { // heat
        float low = smoothstep(1.0, 0.1, uv.y);
        uv.x += k * 0.0022 * low * (sin(uv.y * 90.0 - Clock * 7.0) + sin(uv.y * 47.0 - Clock * 5.0 + uv.x * 20.0));
    }
    return uv;
}

vec3 grade(int look, float k, vec3 c, vec3 tint, vec2 uv) {
    float l = light(c);
    vec3 o = c;
    if (look == 1) { // grey
        o = mix(vec3(l), c, 0.08) * (1.0 - 0.35 * edge(0.55, 1.1));
    } else if (look == 2) { // sepia
        o = mix(vec3(l) * vec3(1.12, 0.95, 0.72), c, 0.15) * (1.0 - 0.45 * edge(0.5, 1.1));
    } else if (look == 3) { // cold
        o = mix(vec3(l), c, 0.7) * vec3(0.82, 0.95, 1.16);
    } else if (look == 4) { // warm
        o = mix(vec3(l), c, 1.08) * vec3(1.12, 1.0, 0.84) + vec3(0.02, 0.01, 0.0);
    } else if (look == 5) { // noir
        o = vec3(smoothstep(0.12, 0.82, l)) * (1.0 - 0.75 * edge(0.4, 1.0));
    } else if (look == 6) { // dream
        o = mix(c, vec3(l), 0.15) * vec3(1.03, 1.0, 1.06) + glow(uv) * 0.55 + 0.03;
        o = mix(o, vec3(1.0, 0.98, 1.0), 0.35 * edge(0.55, 1.15));
    } else if (look == 7) { // danger
        o = mix(vec3(l), c, 0.6) * vec3(1.1, 0.88, 0.86);
        o = mix(o, vec3(0.45, 0.02, 0.02), 0.65 * edge(0.45, 1.05));
    } else if (look == 8) { // faded
        o = mix(vec3(l), c, 0.45) * 0.78 + vec3(0.17, 0.165, 0.15);
    } else if (look == 9) { // vivid
        o = mix(vec3(l), c, 1.55);
        o = mix(o, o * o * (3.0 - 2.0 * o), 0.45);
    } else if (look == 10) { // night
        o = mix(vec3(l), c, 0.35) * vec3(0.26, 0.36, 0.62) * (1.0 - 0.45 * edge(0.4, 1.1));
        o += vec3(0.5, 0.42, 0.2) * smoothstep(0.86, 1.0, l) * step(c.b, c.r - 0.06);
    } else if (look == 11) { // horror
        float beat = 0.92 + 0.08 * noise(vec2(floor(Clock * 9.0), 3.0));
        o = mix(vec3(l), c, 0.22) * vec3(0.72, 0.86, 0.66);
        o = pow(max(o, 0.0), vec3(1.35)) * beat * (1.0 - 0.9 * edge(0.3, 0.98));
    } else if (look == 12) { // tint
        o = mix(vec3(l), c, 0.2) * (tint * 1.25 + 0.08);
    } else if (look == 13) { // negative
        o = 1.0 - c;
    } else if (look == 14) { // night vision
        float grain = noise(gl_FragCoord.xy + floor(Clock * 24.0) * 17.0) - 0.5;
        float seen = pow(l, 0.55) * 1.1 + grain * 0.12;
        seen *= 0.93 + 0.07 * sin(uv.y * InSize.y * TAU / max(4.0, InSize.y / 180.0));
        o = vec3(0.16, 0.95, 0.3) * seen * (1.0 - edge(0.62, 0.92));
    } else if (look == 15) { // old film
        float beat = floor(Clock * 14.0);
        float grain = noise(floor(gl_FragCoord.xy / max(1.0, InSize.y / 540.0)) + beat * 31.0) - 0.5;
        float worn = noise(vec2(floor(uv.x * 420.0), floor(Clock * 5.0)));
        o = vec3(smoothstep(0.02, 0.92, l)) * vec3(1.06, 0.97, 0.8) + grain * 0.16;
        o += step(0.9965, worn) * 0.22;
        o *= (0.93 + 0.1 * noise(vec2(beat, 7.0))) * (1.0 - 0.7 * edge(0.5, 1.08));
    } else if (look == 16) { // vhs
        float off = 0.0032;
        o = vec3(at(uv + vec2(off, 0.0)).r, c.g, at(uv - vec2(off, 0.0)).b);
        o = mix(vec3(light(o)), o, 0.85) * (0.9 + 0.1 * sin(uv.y * 240.0 * TAU)) + 0.03;
        o += (noise(gl_FragCoord.xy + floor(Clock * 24.0) * 13.0) - 0.5) * 0.08;
    } else if (look == 18) { // drunk
        vec2 off = 0.012 * vec2(cos(Clock * 0.9), sin(Clock * 1.4) * 0.6);
        o = c * 0.44 + at(uv + off) * 0.28 + at(uv - off) * 0.28;
        o = mix(vec3(light(o)), o, 1.12);
    } else if (look == 19) { // underwater
        float rays = 0.5 + 0.5 * sin(uv.x * 13.0 + uv.y * 5.0 + sin(Clock * 0.7) * 2.0);
        o = mix(vec3(l), c, 0.6) * vec3(0.42, 0.82, 1.02) + vec3(0.0, 0.05, 0.09);
        o += vec3(0.05, 0.1, 0.11) * rays * smoothstep(0.3, 1.0, uv.y);
        o *= 1.0 - 0.4 * edge(0.5, 1.1);
    } else if (look == 20) { // sketch
        float ink = smoothstep(0.03, 0.16, line(uv, 1.0));
        float stroke = smoothstep(0.35, 0.65, 0.5 + 0.5 * sin((gl_FragCoord.x + gl_FragCoord.y) * 0.9 * 720.0 / InSize.y));
        float shade = (1.0 - smoothstep(0.08, 0.42, l)) * stroke * 0.38;
        float paper = 0.955 + 0.03 * noise(gl_FragCoord.xy);
        o = vec3(paper, paper * 0.985, paper * 0.94) * (1.0 - 0.8 * ink) * (1.0 - shade);
    } else if (look == 21) { // comic
        vec3 rich = mix(vec3(l), c, 1.4);
        o = floor(clamp(rich, 0.0, 1.0) * 5.0 + 0.5) / 5.0;
        o *= 1.0 - smoothstep(0.1, 0.24, line(uv, 1.3));
    } else if (look == 22) { // tunnel
        o = c * (1.0 - edge(0.18, 0.74));
    } else if (look == 23) { // heat
        o = mix(vec3(l), c, 0.95) * vec3(1.08, 1.0, 0.88) + vec3(0.03, 0.015, 0.0);
    }
    return clamp(mix(c, o, k), 0.0, 1.0);
}

void main() {
    ivec4 look = ivec4(vec4(Look0, Look1, Look2, Look3) + 0.5);
    vec4 k = vec4(Amount0, Amount1, Amount2, Amount3);
    vec2 uv = texCoord;
    for (int i = 0; i < 4; i++) uv = bend(look[i], k[i], uv);
    vec3 c = at(uv);
    c = grade(look.x, k.x, c, vec3(Red0, Green0, Blue0), uv);
    c = grade(look.y, k.y, c, vec3(Red1, Green1, Blue1), uv);
    c = grade(look.z, k.z, c, vec3(Red2, Green2, Blue2), uv);
    c = grade(look.w, k.w, c, vec3(Red3, Green3, Blue3), uv);
    fragColor = vec4(c, 1.0);
}
