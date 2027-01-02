#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;
uniform vec2 InSize;
uniform float Power;
uniform float Focus;
uniform float Far;

in vec2 texCoord;
out vec4 fragColor;

const float NEAR = 0.05;
const int TAPS = 40;
const float TURN = 2.39996323;

float depthOf(vec2 at) {
    float z = texture(DepthSampler, at).r * 2.0 - 1.0;
    return 2.0 * NEAR * Far / (Far + NEAR - z * (Far - NEAR));
}

// how much out of focus something at this distance is, 0..1; a person in focus is sharp all through
float blurOf(float depth) {
    float off = max(0.0, abs(depth - Focus) - 0.45);
    return clamp(off / (depth < Focus ? Focus * 0.7 : Focus * 0.9 + 1.5), 0.0, 1.0);
}

// whole numbers go back, not nothing: Veil (it comes with Sable) cannot read a bare "return"
int paint() {
    vec4 own = texture(DiffuseSampler, texCoord);
    if (Power <= 0.001) {
        fragColor = own;
        return 0;
    }
    float depth = depthOf(texCoord);
    float mine = blurOf(depth);
    float reach = Power * InSize.y / 80.0;
    vec3 sum = own.rgb;
    float all = 1.0;
    for (int i = 1; i <= TAPS; i++) {
        float r = sqrt(float(i) / float(TAPS));
        vec2 at = texCoord + vec2(cos(float(i) * TURN), sin(float(i) * TURN)) * r * reach / InSize;
        float d = depthOf(at);
        float b = blurOf(d);
        // things behind take no colour from sharp things in front of them; blurred ones in front do spread
        float size = d < depth ? b : min(b, mine);
        float w = smoothstep(r - 0.15, r + 0.05, size);
        sum += texture(DiffuseSampler, at).rgb * w;
        all += w;
    }
    fragColor = vec4(sum / all, 1.0);
    return 0;
}

void main() {
    paint();
}
