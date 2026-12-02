// @name Hologram Face
// @category Face
// @desc Your face as a flickering blue projection.
// @face
// @param uHue "Hue" 0 1 0.55
// @param uFlicker "Flicker" 0 1 0.5
// @param uLines "Scanlines" 0 1 0.7
vec4 effect(vec2 uv) {
    vec2 l = faceLocal(uv);
    float m = smoothstep(1.25, 0.95, length((l - vec2(0.0, -0.1)) * vec2(0.8, 0.58)));
    float jit = (hash(vec2(floor(uTime * 20.0), floor(uv.y * 60.0))) - 0.5) * 0.01 * uFlicker;
    vec3 s = src(uv + vec2(jit, 0.0)).rgb;
    float y = luma(s);
    vec3 c = hue(uHue) * (0.25 + y * 1.3);
    float scan = 0.5 + 0.5 * sin((uv.y * uResolution.y / S()) * 1.2 - uTime * 10.0);
    c *= mix(1.0, 0.5 + scan * 0.7, uLines);
    c += hue(uHue) * sobel(uv, px() * 2.0 * S()) * 1.5;
    float fl = 1.0 - uFlicker * 0.3 * step(0.93, hash(vec2(floor(uTime * 15.0), 2.0)));
    return vec4(c * fl, m * uFace * 0.92);
}
