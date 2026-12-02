// @name Pencil Sketch
// @category Stylize
// @desc Graphite lines and cross-hatching on paper.
// @param uDark "Line darkness" 0 2 1
// @param uHatch "Hatching" 0 1 0.6
// @param uColor "Colour wash" 0 1 0
vec4 effect(vec2 uv) {
    vec3 c = src(uv).rgb;
    float l = luma(c);
    float e = sobel(uv, px() * 1.2 * S());
    float lines = 1.0 - clamp(e * 2.5 * uDark, 0.0, 1.0);
    vec2 p = toPx(uv) / S();
    float h1 = step(0.5, fract((p.x + p.y) / 6.0));
    float h2 = step(0.5, fract((p.x - p.y) / 6.0));
    float hatch = 1.0;
    hatch -= (1.0 - h1) * smoothstep(0.65, 0.35, l) * 0.35;
    hatch -= (1.0 - h2) * smoothstep(0.4, 0.15, l) * 0.35;
    hatch = mix(1.0, hatch, uHatch);
    float paperN = noise(p * 0.7) * 0.06;
    vec3 paper = vec3(0.96, 0.94, 0.89) - paperN;
    vec3 g = paper * lines * hatch;
    vec3 wash = mix(g, g * (0.55 + 0.6 * c / max(l, 0.05)), uColor);
    return vec4(clamp(wash, 0.0, 1.0), 1.0);
}
