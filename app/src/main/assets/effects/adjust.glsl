// @name Adjust
// @category Color
// @desc Brightness, contrast, saturation and gamma.
// @param uBright "Brightness" -0.5 0.5 0
// @param uContrast "Contrast" 0 2 1
// @param uSat "Saturation" 0 2 1
// @param uGamma "Gamma" 0.3 2.5 1
vec4 effect(vec2 uv) {
    vec3 c = src(uv).rgb;
    c = pow(max(c, 0.0), vec3(1.0 / uGamma));
    c = (c - 0.5) * uContrast + 0.5 + uBright;
    c = mix(vec3(luma(c)), c, uSat);
    return vec4(c, 1.0);
}
