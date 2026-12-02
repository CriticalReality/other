// @name Terminal ASCII
// @category Stylize
// @desc Renders the camera as glowing terminal glyphs.
// @param uSize "Cell size" 6 24 10 1
// @option uMode "Mode" Green|Color|Amber|Mono 0
// @param uRain "Data rain" 0 1 0.5
float glyph(float n, vec2 p) {
    // 4x5 bitmap, p in 0..1
    vec2 g = floor(p * vec2(4.0, 5.0));
    if (g.x < 0.0 || g.y < 0.0 || g.x > 3.0 || g.y > 4.0) return 0.0;
    float idx = g.x + g.y * 4.0;
    return mod(floor(n / exp2(idx)), 2.0);
}
vec4 effect(vec2 uv) {
    vec2 cellPx = vec2(uSize * 0.8, uSize) * S();
    vec2 cell = cellPx / uResolution;
    vec2 bid = floor(uv / cell);
    vec2 bc = (bid + 0.5) * cell;
    vec3 c = src(bc).rgb;
    float l = luma(c);
    float rain = fract(bid.y * 0.03 + uTime * (0.3 + hash(vec2(bid.x, 1.0)) * 0.7));
    l = clamp(l + (smoothstep(0.85, 1.0, rain) * 0.5 - 0.1) * uRain, 0.0, 1.0);
    float n = 0.0;
    float k = floor(l * 8.99);
    if (k < 0.5) n = 0.0;            // ' '
    else if (k < 1.5) n = 131072.0;      // .
    else if (k < 2.5) n = 8224.0;    // :
    else if (k < 3.5) n = 1792.0;    // -
    else if (k < 4.5) n = 10016.0;  // +
    else if (k < 5.5) n = 28784.0;   // =
    else if (k < 6.5) n = 337701.0;  // *
    else if (k < 7.5) n = 719610.0;  // #
    else n = 925078.0;              // @
    vec2 f = fract(uv / cell);
    f = (f - 0.5) * 1.15 + 0.5;
    float g = glyph(n, vec2(f.x, 1.0 - f.y));
    vec3 col;
    if (uMode < 0.5) col = vec3(0.2, 1.0, 0.45);
    else if (uMode < 1.5) col = c / max(max(c.r, max(c.g, c.b)), 0.1);
    else if (uMode < 2.5) col = vec3(1.0, 0.68, 0.15);
    else col = vec3(0.92);
    vec3 outc = col * g * (0.35 + 0.65 * l) + col * 0.04;
    return vec4(outc, 1.0);
}
