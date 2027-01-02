#version 150

// The large moth (D141): panes of coloured glass and metal between them. All places are counted in dots of it.
uniform sampler2D Sampler0;
uniform vec3 Eye;
uniform vec4 Heart;    // the light in its body: where, how strong
uniform float Shine;   // how much the panes let through
uniform float Dim;     // the wing that is farther away
uniform float Time;

in vec3 place;
in vec4 color;
in vec2 uv;
in vec3 normal;

out vec4 fragColor;

// whole numbers go back, not nothing: Veil (it comes with Sable) cannot read a bare "return"
int paint() {
    vec3 n = normalize(normal), look = normalize(Eye - place);
    if (dot(n, look) < 0.0) n = -n;
    vec3 lamp = vec3(-60.0, 90.0, 120.0) - place, heart = Heart.xyz - place;
    float key = max(0.0, dot(n, normalize(lamp)));
    float near = Heart.w / (1.0 + dot(heart, heart) / 900.0);

    vec4 own = texture(Sampler0, uv);
    if (own.a < 0.02) discard;
    if (color.a > 0.75) { // metal
        float edge = n.z > 0.7 || n.z < -0.7 ? 1.0 : 0.0;
        vec3 half_ = normalize(normalize(lamp) + look);
        float glint = pow(max(0.0, dot(n, half_)), 40.0);
        vec3 c = own.rgb * (0.42 + 0.62 * key + 0.70 * near + 0.12 * edge);
        fragColor = vec4((c + own.rgb * glint * 0.7) * Dim, 1.0);
        return 0;
    }
    // glass: each pane is set a little askew, so a glint goes over one after another while the wing moves
    vec2 lean = (color.rg - 0.5) * 0.5;
    vec3 set = normalize(vec3(lean, 1.0) * vec3(1.0, 1.0, n.z < 0.0 ? -1.0 : 1.0));
    float across = dot(set, normalize(normalize(vec3(-40.0 + 60.0 * sin(Time * 0.23), 80.0, 90.0)) + look));
    float glint = smoothstep(0.975, 0.999, across);
    float streak = 0.5 + 0.5 * sin((place.x * 0.62 - place.y) * 0.24);
    float rim = pow(1.0 - abs(dot(set, look)), 3.0);
    vec3 c = own.rgb * (0.72 + 0.55 * near + 0.26 * Shine);
    c += vec3(0.55, 0.75, 1.0) * (glint * (0.10 + 0.22 * floor(streak * 3.0) / 3.0) + rim * 0.16);
    fragColor = vec4(c * Dim, min(1.0, own.a + glint * 0.2));
    return 0;
}

void main() {
    paint();
}
