// @name Light Leak
// @category Light
// @desc Drifting warm film light leaks and lens flares.
// @param uAmount "Amount" 0 1 0.6
// @param uHue "Tint" 0 1 0.05
// @param uSpeed "Drift" 0 2 0.4
vec4 effect(vec2 uv) {
    vec3 c = src(uv).rgb;
    float t = uTime * uSpeed;
    float n = noise(vec2(uv.x * 2.0 + t, uv.y * 1.5 - t * 0.5));
    float leak = smoothstep(0.35, 1.0, n) * smoothstep(0.2, 0.0, min(uv.x, 1.0 - uv.x) - 0.1 * sin(t));
    vec3 lc = hsv2rgb(vec3(uHue + n * 0.08, 0.8, 1.0));
    vec2 fp = vec2(0.75 + 0.1 * sin(t * 0.7), 0.8);
    float flare = 0.02 / (0.02 + length((uv - fp) * vec2(uResolution.x / uResolution.y, 1.0)));
    vec3 col = 1.0 - (1.0 - c) * (1.0 - (lc * leak + lc * flare * 0.5) * uAmount);
    return vec4(col, 1.0);
}
