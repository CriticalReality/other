// @name Cel Shade
// @category Stylize
// @desc Cartoon shading bands with ink outlines.
// @param uBands "Bands" 2 8 4 1
// @param uEdge "Ink sensitivity" 0 1 0.5
// @param uThick "Ink thickness" 0.5 4 1.5
// @param uSat "Saturation" 0 2 1.3
vec4 effect(vec2 uv) {
    vec3 c = src(uv).rgb;
    vec3 hsv = rgb2hsv(c);
    float b = max(uBands - 1.0, 1.0);
    hsv.z = floor(hsv.z * b + 0.5) / b;
    hsv.z = max(hsv.z, 0.08);
    hsv.y = clamp(floor(hsv.y * 4.0 + 0.5) / 4.0 * uSat, 0.0, 1.0);
    vec3 col = hsv2rgb(hsv);
    float e = sobel(uv, px() * uThick * S());
    float t = mix(0.8, 0.1, uEdge);
    col *= 1.0 - smoothstep(t, t * 1.3, e);
    return vec4(col, 1.0);
}
