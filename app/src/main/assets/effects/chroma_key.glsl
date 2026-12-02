// @name Color Pop
// @category Color
// @desc Keeps one colour, turns everything else grey.
// @param uHue "Keep hue" 0 1 0.0
// @param uRange "Range" 0.02 0.3 0.08
vec4 effect(vec2 uv) {
    vec3 c = src(uv).rgb;
    vec3 hsv = rgb2hsv(c);
    float d = abs(fract(hsv.x - uHue + 0.5) - 0.5);
    float keep = smoothstep(uRange, uRange * 0.5, d) * smoothstep(0.15, 0.3, hsv.y);
    return vec4(mix(vec3(luma(c)), c * 1.1, keep), 1.0);
}
