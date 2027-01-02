#version 150

// The blocks of a land in the sky (D188): which square a place is on, and what stands there. Used by ball.fsh, which has
// the uniforms and the names of what a block can be.

// --- where a block is: the side of the cube, its square there and how high it is ---

float N, S; // blocks from the middle of a side to its edge, and blocks for one radian
vec3 A, B, M;
int Side;

void side(vec3 p) {
    vec3 a = abs(p);
    if (a.x >= a.y && a.x >= a.z) { M = vec3(sign(p.x), 0, 0); A = vec3(0, 1, 0); B = vec3(0, 0, 1); Side = p.x > 0.0 ? 1 : 0; }
    else if (a.y >= a.z) { M = vec3(0, sign(p.y), 0); A = vec3(1, 0, 0); B = vec3(0, 0, 1); Side = p.y > 0.0 ? 3 : 2; }
    else { M = vec3(0, 0, sign(p.z)); A = vec3(1, 0, 0); B = vec3(0, 1, 0); Side = p.z > 0.0 ? 5 : 4; }
}

vec2 on(vec3 p) {
    return atan(vec2(dot(p, A), dot(p, B)) / dot(p, M)) * S;
}

vec3 dir(vec2 g) {
    vec2 u = tan(g / S);
    return normalize(M + A * u.x + B * u.y);
}

// --- what stands on one square ---

ivec2 C, Lot; // the square, and where it is in its lot
int Kind, Cap, Crown, Top, Form, High, More; // what grows or is built here from Top up to Crown
const int LAVA = -6; // how high it stands in the gaps between the plates
float Gap, Open; // blocks to the next gap, and how much of the sky is seen from here
bool Torn; // this square is a part of a gap
bool Clouded, Across; // the houses of a lot stand the other way round
ivec2 Trunk;

vec2 id() { // the same number for the whole lot
    return floor((vec2(C) + 0.5) / float(LOT)) + float(Side) * 77.0;
}

// whole numbers go back, not nothing: Veil (it comes with Sable) cannot read a bare "return"
int column() {
    int n = int(N);
    ivec2 at = ivec2(Side % 3, Side / 3) * 2 * n + C + n;
    ivec4 v = ivec4(texelFetch(Land, at, 0) * 255.0 + 0.5);
    vec4 z = texelFetch(Land, at + ivec2(0, 4 * n), 0);
    Gap = z.r * 255.0 / 8.0;
    Open = z.b;
    Torn = false;
    Kind = v.r >> 4;
    Cap = (v.r & 15) * 3 - 1;
    Top = v.g;
    Form = v.b & 7;
    Clouded = (v.b & 8) != 0;
    Across = (v.b & 16) != 0;
    More = v.b >> 5;
    Crown = Top - 1 + v.a;
    if (Crack > 0.0) {
        float wide = 0.0;
        int sunk = int(z.g * 255.0 * Crack * 1.3);
        Top -= sunk;
        Crown -= sunk;
        if (Gap < Wide * 1.2) {
            float open = 1.0 - Crack * 1.5;
            wide = Wide * smoothstep(open, open + 0.25, dot(dir(vec2(C) + 0.5), Facing));
            Gap -= wide;
            Torn = Gap < 0.0;
        } else Gap = 9.0;
        if (Torn) { // down in steps to the fire
            Top = max(LAVA, Top - 1 - int(-Gap * 6.0));
            Crown = Top - 1;
            Form = 0;
            return 0;
        }
    }
    if (Form > 0) {
        Lot = C - ivec2(floor((vec2(C) + 0.5) / float(LOT))) * LOT - 2;
        if (Across) Lot = Lot.yx;
        High = Form == 1 ? 3 : Form == 2 ? 6 : Form == 3 ? 8 + 3 * More : 4;
    }
    if ((Form == 0 || Form == 6) && v.a > 0) { // its place under a tree
        int k = v.a - 1;
        Trunk = ivec2(k % 5, k / 5 % 5) - 2;
        High = 5 + k / 25;
        Crown = Top + High;
    }
    return 0;
}

int tree(int y) {
    int r = max(abs(Trunk.x), abs(Trunk.y)), tall = High;
    bool grows = Kind != 3 && Kind != 8 && Kind != 10 && Kind != 11;
    if (r == 0 && y < tall - 1 && grows) return TRUNK;
    bool corner = abs(Trunk.x) == r && abs(Trunk.y) == r;
    if (Kind == 3 || Kind == 8) return r == 0 && y < tall - 3 || abs(Trunk.x) == 1 && Trunk.y == 0 && y == (Trunk.x > 0 ? 1 : 2) && tall > 5 ? LEAVES : NONE;
    if (Kind == 10 || Kind == 11) return r <= (y < 2 ? 1 : 0) && !(corner && r > 0) && y < tall ? LEAVES : NONE;
    if (Kind == 12) { // a spruce gets narrower in steps
        int k = tall + 1 - y;
        return y > 1 && k >= 0 && r <= (k == 0 ? 0 : k % 2 == 1 ? 1 : 2) && !(r == 2 && corner) ? LEAVES : NONE;
    }
    return y >= tall - 3 && y < tall && r <= (y > tall - 2 ? 1 : 2) && !(corner && (r == 2 || y == tall - 1)) ? LEAVES : NONE;
}

// a roof over walls from a to b, its ridge along x
int roof(ivec2 p, int y, ivec2 a, ivec2 b, int over) {
    int lo = a.y - 1 + y, hi = b.y + 1 - y;
    if (y < 0 || lo > hi || p.x < a.x - over || p.x > b.x + over || p.y < lo || p.y > hi) return NONE;
    if (p.y == lo || p.y == hi) return ROOF;
    return p.x >= a.x && p.x <= b.x ? WALL : NONE;
}

int walls(ivec2 p, int y, ivec2 a, ivec2 b, int high) {
    if (y >= high || any(lessThan(p, a)) || any(greaterThan(p, b))) return NONE;
    bool post = (p.x == a.x || p.x == b.x) && (p.y == a.y || p.y == b.y);
    return post || (high > 4 && high < 8 && y == 3) ? FRAME : WALL;
}

int ship(int y) {
    ivec2 o = Lot - ivec2(3, 3);
    int w = abs(o.y);
    if (y < 2) return w <= (o.x > 2 ? 0 : 1) && o.x > -4 && o.x < 5 && (y == 0 || w == 1 || o.x > 2 || o.x < -2) ? WALL : NONE;
    if (o.x < -1) return y == 2 && w <= 1 && o.x > -4 ? WALL : NONE;
    if (o == ivec2(0)) return FRAME;
    return o.x == 1 && w <= 2 && y > 2 && y < 8 ? ROOF : NONE;
}

int house(int y) {
    if (Form == 7) return ship(y);
    if (Lot == ivec2(0)) return y < 3 ? POST : y == 3 ? LAMP : NONE;
    if (min(Lot.x, Lot.y) < 0) return NONE;
    if (Form == 3) {
        if (y >= High && all(greaterThan(Lot, ivec2(1))) && all(lessThan(Lot, ivec2(7))))
            return y < High + 2 && Lot.x > 2 && Lot.x < 5 && Lot.y == 4 ? CHIMNEY : NONE;
        return walls(Lot, y, ivec2(1), ivec2(7), High + 1);
    }
    if (Form == 4) {
        ivec2 a = ivec2(1, 3), b = ivec2(3, 5);
        int w = walls(Lot, y, a, b, 9);
        if (w != NONE) return w == FRAME ? WALL : w;
        ivec2 o = abs(Lot - ivec2(2, 4));
        if (y >= 9 && y < 14 && max(o.x, o.y) <= (y == 9 ? 2 : y < 12 ? 1 : 0)) return ROOF;
        w = walls(Lot, y, ivec2(4, 2), ivec2(7, 6), 4);
        return w != NONE ? w : roof(Lot, y - 4, ivec2(4, 2), ivec2(7, 6), 0);
    }
    ivec2 a = ivec2(2, 2 + (More & 1)), b = ivec2(6, 6);
    if (y < High + 4 && Lot == ivec2(5, a.y + 1) && y >= High && More > 1) return CHIMNEY;
    int w = walls(Lot, y, a, b, High);
    return w != NONE ? w : roof(Lot, y - High, a, b, 1);
}

int block(int y) {
    if (y < Top) return GROUND;
    y -= Top;
    if (y + Top > Crown) return NONE;
    return Form > 0 && Form != 5 && Form != 6 ? house(y) : tree(y);
}
