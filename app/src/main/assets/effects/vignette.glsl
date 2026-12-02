// @name Vignette
// @category Color
// @desc Darkened (or neon tinted) edges.
// @param uAmount "Amount" 0 1 0.6
// @param uSoft "Softness" 0.1 1 0.5
// @param uHue "Tint hue" 0 1 0.8
// @param uTintAmt "Tint" 0 1 0
vec4 effect(vec2 uv) {
    vec3 c = src(uv).rgb;
    vec2 d = (uv - 0.5) * vec2(uResolution.x / uResolution.y, 1.0) * 1.4;
    float v = smoothstep(1.0 - uSoft * 0.8, 1.0 + uSoft * 0.2, length(d)) * uAmount;
    vec3 edge = mix(vec3(0.0), hsv2rgb(vec3(uHue, 0.9, 0.9)), uTintAmt);
    return vec4(mix(c, edge, v), 1.0);
}
