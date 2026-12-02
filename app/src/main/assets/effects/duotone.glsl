// @name Duotone
// @category Color
// @desc Maps shadows and highlights to two neon hues.
// @param uHueA "Shadow hue" 0 1 0.72
// @param uHueB "Highlight hue" 0 1 0.5
// @param uContrast "Contrast" 0.5 2 1.2
vec4 effect(vec2 uv) {
    float l = clamp((luma(src(uv).rgb) - 0.5) * uContrast + 0.5, 0.0, 1.0);
    vec3 a = hsv2rgb(vec3(uHueA, 0.85, 0.25));
    vec3 b = hsv2rgb(vec3(uHueB, 0.6, 1.0));
    return vec4(mix(a, b, smoothstep(0.0, 1.0, l)), 1.0);
}
