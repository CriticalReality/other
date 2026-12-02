// @name Film Grade
// @category Color
// @desc Temperature, tint, faded blacks and vibrance.
// @param uTemp "Temperature" -1 1 0.2
// @param uTint "Tint" -1 1 0
// @param uFade "Fade" 0 0.4 0.08
// @param uVibrance "Vibrance" -1 1 0.3
vec4 effect(vec2 uv) {
    vec3 c = src(uv).rgb;
    c *= vec3(1.0 + uTemp * 0.12, 1.0 + uTint * 0.08, 1.0 - uTemp * 0.12);
    float mx = max(c.r, max(c.g, c.b));
    float mn = min(c.r, min(c.g, c.b));
    float sat = mx - mn;
    c = mix(vec3(luma(c)), c, 1.0 + uVibrance * (1.0 - sat));
    c = uFade + c * (1.0 - uFade);
    c = mix(c, c * c * (3.0 - 2.0 * c), 0.3);
    return vec4(c, 1.0);
}
