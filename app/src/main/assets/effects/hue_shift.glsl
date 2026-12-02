// @name Hue Cycle
// @category Color
// @desc Rotates every hue; animate for a rainbow sweep.
// @param uHue "Shift" 0 1 0.5
// @param uSpeed "Cycle speed" 0 1 0
// @param uSat "Saturation" 0 2 1.2
vec4 effect(vec2 uv) {
    vec3 hsv = rgb2hsv(src(uv).rgb);
    hsv.x = fract(hsv.x + uHue + uTime * uSpeed);
    hsv.y = clamp(hsv.y * uSat, 0.0, 1.0);
    return vec4(hsv2rgb(hsv), 1.0);
}
