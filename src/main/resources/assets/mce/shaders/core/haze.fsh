#version 150

// The light and the haze of a scene over the world (D193). Part 0 multiplies the picture, part 1 is laid over it. What
// is far goes over into the sky that is behind it there, not into one colour for all sides.

#moj_import <mce:air.glsl>
#moj_import <mce:tone.glsl>

uniform sampler2D Depth, Solid;
uniform mat4 Back;
uniform vec3 Light;
uniform float Much, Far, Part, Before;

in vec3 way;
out vec4 fragColor;

// whole numbers go back, not nothing: Veil (it comes with Sable) cannot read a bare "return"
int paint() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    float depth = texelFetch(Depth, at, 0).r;
    if (depth >= 1.0) discard;
    // the second time only what one sees through, or what hangs before the rest
    if (Before > 0.5 && depth >= texelFetch(Solid, at, 0).r - 1e-7) discard;
    if (Part < 0.5) {
        // a pack lights shade with its own cold colour, so the tone of a warm light is laid on twice, its strength once
        vec3 tint = Light / max(max(Light.r, Light.g), max(Light.b, 0.01));
        tint = mix(vec3(1.0), tint, clamp((Light.r - Light.b) * 4.0, 0.0, 1.0));
        fragColor = vec4(mix(vec3(1.0), Light * tint, Much), 1.0);
        return 0;
    }
    vec2 uv = (vec2(at) + 0.5) / vec2(textureSize(Depth, 0));
    vec4 p = Back * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    vec3 to = p.xyz / p.w;
    float far = length(to);
    vec3 d = to / max(far, 0.001);
    float x = far / Far, mist = 1.0 - exp(-2.6 * pow(x, 1.5));
    mist = max(mist * 0.94, smoothstep(0.85, 1.0, x));
    // some of the sky lies on what is near too: a black thing is never quite black before it
    mist = max(mist, 0.07 * smoothstep(1.0, 10.0, far));
    // as many clouds as there are up there, without their edges
    vec3 c = mix(dome(d), Cloud * 0.86, Clouds * 0.75 * smoothstep(0.04, 0.30, d.y));
    fragColor = vec4(stored(held(c)), mist * Much);
    return 0;
}

void main() {
    paint();
}
