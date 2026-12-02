// @name 1-Bit Dither
// @category Stylize
// @desc Ordered Bayer dithering into two-tone retro palettes.
// @param uScale "Pixel size" 1 8 2 1
// @param uContrast "Contrast" 0.5 2 1.2
// @option uPal "Palette" Mono|Pocket|Amber|Cyan|Paper 0
vec4 effect(vec2 uv) {
    vec2 cell = (uScale * S()) / uResolution;
    vec2 bid = floor(uv / cell);
    float l = luma(src((bid + 0.5) * cell).rgb);
    l = clamp((l - 0.5) * uContrast + 0.5, 0.0, 1.0);
    float on = step(bayer8(bid), l);
    vec3 a = vec3(0.0); vec3 b = vec3(1.0);
    if (uPal > 0.5 && uPal < 1.5) { a = vec3(0.06, 0.12, 0.07); b = vec3(0.78, 0.88, 0.55); }
    else if (uPal > 1.5 && uPal < 2.5) { a = vec3(0.08, 0.03, 0.0); b = vec3(1.0, 0.7, 0.2); }
    else if (uPal > 2.5 && uPal < 3.5) { a = vec3(0.02, 0.03, 0.12); b = vec3(0.3, 0.95, 1.0); }
    else if (uPal > 3.5) { a = vec3(0.15, 0.12, 0.2); b = vec3(0.95, 0.92, 0.84); }
    return vec4(mix(a, b, on), 1.0);
}
