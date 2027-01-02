#version 150

// How much of the light of the sun comes to a place (D212). Part 3: for every second dot each way; 1 the rays in the air,
// for every fourth dot. sun_lay.fsh lays both on the picture.
in vec3 way;

#moj_import <mce:blocks.glsl>

uniform sampler2D Depth, Bodies;
uniform mat4 Back;
uniform vec3 SunAt;
uniform float Part, Much, Far, Count, Time;

out vec4 fragColor;

const float DISC = 0.03; // half as wide as the sun is seen: the farther a shadow falls the softer it is

vec3 seen(ivec2 at) {
    ivec2 size = textureSize(Depth, 0);
    at = clamp(at, ivec2(0), size - 1);
    vec4 p = Back * vec4(vec3((vec2(at) + 0.5) / vec2(size), texelFetch(Depth, at, 0).r) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

// the way a face looks, taken from the side where the picture does not break off
vec3 face(ivec2 at, vec3 p) {
    vec3 a = seen(at + ivec2(1, 0)) - p, b = p - seen(at - ivec2(1, 0));
    vec3 c = seen(at + ivec2(0, 1)) - p, e = p - seen(at - ivec2(0, 1));
    ivec2 last = textureSize(Depth, 0) - 1;
    bool right = at.x < 1 || at.x < last.x && dot(a, a) < dot(b, b);
    bool up = at.y < 1 || at.y < last.y && dot(c, c) < dot(e, e);
    vec3 n = cross(right ? a : b, up ? c : e);
    float l = length(n);
    if (l < 1e-12) return vec3(0.0, 1.0, 0.0);
    n /= l;
    return dot(n, p) > 0.0 ? -n : n;
}

// what stands high farther away than the grid reaches
float hill(vec3 p, vec3 l) {
    vec2 c = floor(p.xz), w = l.xz, s = sign(w), step_ = 1.0 / max(abs(w), vec2(1e-5));
    vec2 side = (s * (c - p.xz) + s * 0.5 + 0.5) * step_;
    float y = p.y;
    if (ground(c) > y + 0.02) return 0.0;
    for (int i = 0; i < 28 && y < Roof; i++) {
        float t = min(side.x, side.y);
        if (side.x < side.y) { side.x += step_.x; c.x += s.x; } else { side.y += step_.y; c.y += s.y; }
        y = p.y + l.y * t;
        if (max(abs(c.x - Eye.x), abs(c.y - Eye.z)) > 126.0) break;
        if (ground(c) > y + 0.02) return 0.0;
    }
    return 1.0;
}

vec3 turn(vec4 q, vec3 v) {
    vec3 t = 2.0 * cross(q.xyz, v);
    return v + q.w * t + cross(q.xyz, t);
}

// the boxes of a body between here and the sun; "o" is seen from the eye
float body(int row, vec3 o, vec3 l) {
    int n = int(texelFetch(Bodies, ivec2(1, row), 0).z);
    for (int i = 0; i < n; i++) {
        vec4 q = texelFetch(Bodies, ivec2(4 + 3 * i, row), 0) * vec4(-1.0, -1.0, -1.0, 1.0);
        vec3 a = turn(q, o - texelFetch(Bodies, ivec2(2 + 3 * i, row), 0).xyz), d = turn(q, l);
        vec3 wide = texelFetch(Bodies, ivec2(3 + 3 * i, row), 0).xyz, k = 1.0 / (d + vec3(lessThan(abs(d), vec3(1e-5))) * 2e-5);
        vec3 near = -a * k - abs(k) * wide, far = -a * k + abs(k) * wide;
        if (most(near) < least(far) && most(near) > 0.015) return 0.0;
    }
    return 1.0;
}

// up to three bodies that may stand before the sun
ivec3 before(vec3 o, vec3 l) {
    ivec3 out_ = ivec3(-1);
    int have = 0;
    for (int i = 0; i < int(Count) && have < 3; i++) {
        vec4 ball = texelFetch(Bodies, ivec2(0, i), 0);
        vec3 to = ball.xyz - o;
        float along = dot(to, l);
        if (along < -ball.w || along > 40.0 || dot(to, to) - along * along > (ball.w + along * DISC) * (ball.w + along * DISC)) continue;
        vec4 size = texelFetch(Bodies, ivec2(1, i), 0); // it throws a shadow on itself only when its boxes are just where it is seen
        float up = o.y - (ball.y - size.y * 0.5);
        if (size.w < 0.5 && up > 0.07 && up < size.y + 0.15 && max(abs(to.x), abs(to.z)) < size.x) continue;
        out_[have++] = i;
    }
    return out_;
}

vec3 ray(vec3 grid, vec3 o, vec3 l, ivec3 who) {
    float left = 1.0;
    for (int i = 0; i < 3 && who[i] >= 0; i++) left *= body(who[i], o, l);
    return left <= 0.0 ? vec3(0.0) : through(grid, l) * left;
}

// first the rim of the sun is asked at three places; only where they do not agree it is looked closer
vec3 sun(vec3 o, vec3 l, float far) {
    ivec3 who = far < 56.0 ? before(o, l) : ivec3(-1);
    if (far > 44.0) return ray(Inside + o, o, l, who); // so far away its rim is thinner than a dot
    vec3 u = normalize(cross(l, vec3(0.0, 0.0, 1.0))), v = cross(l, u), g = Inside + o, sum = vec3(0.0), low = vec3(1.0), high = vec3(0.0);
    for (int i = 0; i < 9; i++) {
        float a = float(i) * 2.0944 + (i < 3 ? 0.4 : i < 6 ? 1.1 : 1.9), r = i < 3 ? 1.0 : i < 6 ? 0.72 : 0.38;
        vec3 one = ray(g, o, normalize(l + (u * cos(a) + v * sin(a)) * DISC * r), who);
        sum += one;
        low = min(low, one);
        high = max(high, one);
        if (i == 2 && (far > 20.0 || most(high - low) < 0.05)) return sum / 3.0;
    }
    return sum / 9.0;
}

// a face of a block looks straight one way; light on it has the dots of its picture, as long as these can be seen
vec3 dots(vec3 to, float far, inout vec3 n) {
    vec3 whole = abs(n);
    if (most(whole) <= 0.985) return to;
    n = sign(n) * step(0.5, whole);
    vec3 w = Inside + to;
    return mix(mix((floor(w * 16.0) + 0.5) / 16.0, w, step(0.5, whole)) - Inside, to, smoothstep(16.0, 40.0, far));
}

// whether it is a dot of somebody
bool someone(vec3 o) {
    for (int i = 0; i < int(Count); i++) {
        vec4 ball = texelFetch(Bodies, ivec2(0, i), 0), size = texelFetch(Bodies, ivec2(1, i), 0);
        float up = o.y - (ball.y - size.y * 0.5);
        if (up > 0.07 && up < size.y + 0.15 && max(abs(o.x - ball.x), abs(o.z - ball.z)) < size.x) return true;
    }
    return false;
}

// how much sun comes to a place, half as strong as it is. The last number: 0 it looks away from the sun, so nothing is
// known; 1 it is counted; a little more than 0 and less than 1 the same for a body
vec4 comes(vec3 to, vec3 n, vec3 l) {
    float far = length(to), body_ = far < 56.0 && someone(to) ? 0.2 : 0.0;
    vec3 p = dots(to, far, n);
    if (dot(n, l) <= 0.0) return vec4(0.0, 0.0, 0.0, body_);
    p += n * (0.02 + far * 0.0012);
    float wide = max(abs(to.x), abs(to.z)), in_ = 1.0 - smoothstep(76.0, 84.0, wide);
    vec3 falls = vec3(0.0), g = Inside + p;
    if (g.y < 1.0 || g.y > ROOM.y - 1.0) in_ = 0.0;
    if (in_ > 0.0) falls += sun(p, l, far) * in_;
    if (in_ < 1.0) falls += mix(1.0, hill(Eye + p, l), smoothstep(118.0, 100.0, wide)) * (1.0 - in_);
    if (most(falls) > 0.0) falls *= 1.0 - 0.5 * cloud(to, l);
    if (block(g + n * 0.1) == WATER) { // light runs over the ground of a lake in a net
        vec2 w = Eye.xz + p.xz + l.xz * 0.5;
        float net = 1.0 - abs(wave(w, Time * 2.0) - 0.5) * 7.0;
        falls *= 0.72 + 0.95 * max(net, 0.0) * exp(-far * 0.04);
    }
    return vec4(falls * 0.5, 1.0 - body_);
}

// deep under the ground there is no sun and nothing of this
float open(vec3 to) {
    float deep = 1.0 - smoothstep(9.0, 18.0, ground(Eye.xz + to.xz) - Eye.y - to.y);
    return deep * Much * smoothstep(1.0, 0.55, length(to) / Far);
}

// whole numbers go back, not nothing: Veil (it comes with Sable) cannot read a bare "return"
int paint() {
    if (Part > 2.5) {
        ivec2 at = min(ivec2(gl_FragCoord.xy) * 2, textureSize(Depth, 0) - 1);
        fragColor = vec4(0.0);
        if (texelFetch(Depth, at, 0).r >= 1.0) return 0;
        vec3 to = seen(at);
        if (open(to) > 0.0) fragColor = comes(to, face(at, to), SunAt.y > 0.0 ? SunAt : -SunAt);
        return 0;
    }
    vec3 d = normalize(way), l = SunAt.y > 0.0 ? SunAt : -SunAt;
    vec2 size = vec2(textureSize(Depth, 0));
    ivec2 at = min(ivec2(gl_FragCoord.xy * 4.0), ivec2(size) - 1);
    float far = texelFetch(Depth, at, 0).r >= 1.0 ? 96.0 : min(length(seen(at)), 96.0), sum = 0.0, grain = h2(gl_FragCoord.xy);
    for (int i = 0; i < 14; i++) {
        float s = (float(i) + grain) / 14.0;
        vec3 q = Eye + d * far * s;
        float lit = 1.0, up = 0.9;
        for (int k = 0; k < 9 && lit > 0.0; k++) {
            vec3 e = q + l * up;
            if (e.y > Roof) break;
            if (max(abs(e.x - Eye.x), abs(e.z - Eye.z)) < 126.0 && ground(e.xz) > e.y) lit = 0.0;
            up *= 1.62;
        }
        sum += lit;
    }
    float straight = pow(max(dot(d, l), 0.0), 5.0);
    float much = sum / 14.0 * (1.0 - exp(-far * 0.016)) * (0.14 + 0.86 * straight);
    fragColor = vec4(much, much, much, 1.0);
    return 0;
}

void main() {
    paint();
}
