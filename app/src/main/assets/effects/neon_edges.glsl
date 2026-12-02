// @name Neon Edges
// @category Stylize
// @desc Glowing outlines that cycle through the spectrum.
// @param uGlow "Glow" 0.5 4 1.6
// @param uHueSpeed "Hue speed" 0 2 0.3
// @param uKeep "Keep image" 0 1 0.1
vec4 effect(vec2 uv) {
    float e = sobel(uv, px() * 1.5 * S());
    float e2 = sobel(uv, px() * 4.0 * S()) * 0.5;
    float h = fract(uv.y * 0.6 + uv.x * 0.3 + uTime * uHueSpeed);
    vec3 col = hue(h) * clamp(e * uGlow * 2.0, 0.0, 1.5) + hue(h + 0.15) * clamp(e2 * uGlow, 0.0, 1.0) * 0.6;
    col += src(uv).rgb * uKeep;
    return vec4(col, 1.0);
}
