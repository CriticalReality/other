// @name Thermal
// @category Color
// @desc Heat-camera false colour.
// @option uMode "Palette" Iron|Rainbow|Arctic 0
// @param uGain "Gain" 0.5 2 1.1
vec3 iron(float t) {
    vec3 c = mix(vec3(0.0, 0.0, 0.1), vec3(0.45, 0.0, 0.6), smoothstep(0.0, 0.3, t));
    c = mix(c, vec3(0.95, 0.15, 0.1), smoothstep(0.25, 0.55, t));
    c = mix(c, vec3(1.0, 0.75, 0.0), smoothstep(0.5, 0.8, t));
    return mix(c, vec3(1.0, 1.0, 0.85), smoothstep(0.8, 1.0, t));
}
vec4 effect(vec2 uv) {
    vec3 s = src(uv).rgb;
    float t = clamp(luma(s) * uGain + (s.r - s.b) * 0.15, 0.0, 1.0);
    vec3 c;
    if (uMode < 0.5) c = iron(t);
    else if (uMode < 1.5) c = hsv2rgb(vec3(0.7 * (1.0 - t), 1.0, 0.4 + 0.6 * t));
    else c = mix(vec3(0.0, 0.05, 0.2), mix(vec3(0.0, 0.6, 1.0), vec3(1.0), smoothstep(0.6, 1.0, t)), smoothstep(0.0, 0.6, t));
    return vec4(c, 1.0);
}
