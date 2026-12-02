
// ===== NeonCam layer compositor (appended after the effect) =====
vec3 nc_blend(vec3 b, vec3 f, float m) {
    if (m < 0.5) return f;                                   // Normal
    if (m < 1.5) return min(b + f, 1.0);                     // Add
    if (m < 2.5) return b * f;                               // Multiply
    if (m < 3.5) return 1.0 - (1.0 - b) * (1.0 - f);         // Screen
    if (m < 4.5) return mix(2.0 * b * f, 1.0 - 2.0 * (1.0 - b) * (1.0 - f), step(0.5, b)); // Overlay
    if (m < 5.5) return abs(b - f);                          // Difference
    if (m < 6.5) return max(b, f);                           // Lighten
    return min(b, f);                                        // Darken
}
void main() {
    vec4 base = texture2D(uInput, vUv);
    vec4 fx = effect(vUv);
    vec3 c = nc_blend(base.rgb, clamp(fx.rgb, 0.0, 1.0), uBlend);
    gl_FragColor = vec4(mix(base.rgb, c, clamp(uOpacity * fx.a, 0.0, 1.0)), 1.0);
}
