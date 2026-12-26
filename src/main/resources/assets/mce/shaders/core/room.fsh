#version 150

// A wall of blocks in the dark and the lamps before it (D127, D143): the light of every dot is counted here.
uniform sampler2D Sampler0;
uniform mat4 Where0;   // four lamps in each: x, y, how far they reach
uniform mat4 Where1;
uniform mat4 Where2;
uniform mat4 Where3;
uniform mat4 Tone0;    // and their colours
uniform mat4 Tone1;
uniform mat4 Tone2;
uniform mat4 Tone3;
uniform float Base;

in vec2 uv;
in vec2 place;

out vec4 fragColor;

vec3 lamps(mat4 where, mat4 tone) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        if (where[i].z <= 0.0) continue;
        float d = length((place - where[i].xy) * vec2(1.0, 1.15)) / where[i].z, much = max(0.0, 1.0 - d);
        sum += tone[i].rgb * much * much;
    }
    return sum;
}

void main() {
    vec3 light = vec3(0.035, 0.045, 0.08) + lamps(Where0, Tone0) + lamps(Where1, Tone1) + lamps(Where2, Tone2) + lamps(Where3, Tone3);
    vec4 own = texture(Sampler0, uv.x == 1.0 || uv.y == 1.0 ? uv : fract(uv));
    if (own.a < 0.01) discard;
    fragColor = vec4(own.rgb * min(vec3(1.0), light * Base), own.a);
}
