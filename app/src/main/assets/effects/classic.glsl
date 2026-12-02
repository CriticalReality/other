// @name Classic
// @category Color
// @desc Black & white, noir, sepia or inverted.
// @option uMode "Look" Grayscale|Noir|Sepia|Invert 1
vec4 effect(vec2 uv) {
    vec3 c = src(uv).rgb;
    float l = luma(c);
    if (uMode < 0.5) return vec4(vec3(l), 1.0);
    if (uMode < 1.5) { float n = smoothstep(0.15, 0.85, l); return vec4(vec3(n * n * (3.0 - 2.0 * n)), 1.0); }
    if (uMode < 2.5) return vec4(vec3(l) * vec3(1.07, 0.88, 0.66) + vec3(0.03, 0.02, 0.0), 1.0);
    return vec4(1.0 - c, 1.0);
}
