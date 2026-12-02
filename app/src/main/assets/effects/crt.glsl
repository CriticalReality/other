// @name CRT Monitor
// @category Retro
// @desc Curved glass, scanlines, phosphor mask and bloom.
// @param uCurve "Curvature" 0 0.5 0.18
// @param uScan "Scanlines" 0 1 0.55
// @param uMask "Phosphor mask" 0 1 0.4
// @param uGlow "Glow" 0 1 0.35
vec4 effect(vec2 uv) {
    vec2 c = uv * 2.0 - 1.0;
    c *= 1.0 + uCurve * dot(c.yx, c.yx) * vec2(0.25, 0.35);
    vec2 q = c * 0.5 + 0.5;
    if (q.x < 0.0 || q.x > 1.0 || q.y < 0.0 || q.y > 1.0) return vec4(0.0, 0.0, 0.0, 1.0);
    vec2 o = px() * 1.5 * S();
    vec3 col = vec3(src(q + vec2(o.x, 0.0)).r, src(q).g, src(q - vec2(o.x, 0.0)).b);
    vec3 bl = (src(q + o * 3.0).rgb + src(q - o * 3.0).rgb + src(q + vec2(o.x, -o.y) * 3.0).rgb + src(q + vec2(-o.x, o.y) * 3.0).rgb) * 0.25;
    col += bl * bl * uGlow;
    float lines = uResolution.y / (3.0 * S());
    float s = 0.5 + 0.5 * sin(q.y * lines * PI * 2.0);
    col *= mix(1.0, 0.55 + 0.6 * s, uScan);
    float m = mod(floor(toPx(q).x / S()), 3.0);
    vec3 mask = vec3(m < 0.5 ? 1.0 : 0.6, (m > 0.5 && m < 1.5) ? 1.0 : 0.6, m > 1.5 ? 1.0 : 0.6);
    col *= mix(vec3(1.0), mask * 1.25, uMask);
    float vig = smoothstep(1.4, 0.6, length(c * vec2(0.9, 1.0)));
    col *= vig;
    col *= 0.97 + 0.03 * sin(uTime * 60.0);
    return vec4(col, 1.0);
}
