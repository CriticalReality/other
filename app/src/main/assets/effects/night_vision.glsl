// @name Night Vision
// @category Color
// @desc Green intensifier tube with noise and scope vignette.
// @param uGain "Gain" 0.5 4 1.8
// @param uNoise "Noise" 0 1 0.35
// @param uScope "Scope" 0 1 0.5
vec4 effect(vec2 uv) {
    float l = luma(src(uv).rgb) * uGain;
    float n = hash(toPx(uv) + fract(uTime * 13.0) * 100.0);
    l += (n - 0.5) * 0.3 * uNoise;
    vec3 c = vec3(0.1, 1.0, 0.25) * l + vec3(0.0, 0.05, 0.0);
    c *= 0.9 + 0.1 * sin(uv.y * uResolution.y * 1.2 / S());
    vec2 d = (uv - 0.5) * vec2(uResolution.x / uResolution.y, 1.0);
    float vig = smoothstep(0.55, 0.35, length(d));
    c *= mix(1.0, vig, uScope);
    return vec4(c, 1.0);
}
