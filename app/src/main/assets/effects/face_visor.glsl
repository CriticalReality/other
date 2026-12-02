// @name Cyber Visor
// @category Face
// @desc Holographic HUD visor locked over your eyes.
// @face
// @param uHue "Hue" 0 1 0.52
// @param uDark "Tint" 0 1 0.65
// @param uScan "Scan speed" 0 3 1
float sdRoundBox(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}
vec4 effect(vec2 uv) {
    vec2 l = faceLocal(uv);
    l.y -= 0.02;
    float bend = l.x * l.x * 0.12;
    vec2 q = vec2(l.x, l.y + bend);
    float d = sdRoundBox(q, vec2(1.15, 0.26), 0.2);
    vec3 neon = hue(uHue);
    vec3 neon2 = hue(uHue + 0.12);
    float inside = smoothstep(0.01, -0.01, d);
    float rim = glow(abs(d), 0.015) * 0.8;
    float scan = smoothstep(0.03, 0.0, abs(fract(q.y * 2.0 - uTime * uScan) - 0.5) - 0.45);
    float grid = step(0.94, fract(q.x * 10.0)) * 0.4;
    vec3 base = src(uv).rgb;
    vec3 glass = mix(base, base * vec3(0.2, 0.3, 0.45), uDark) + neon * (0.12 + scan * 0.35 + grid * 0.3) + neon2 * smoothstep(0.26, -0.1, q.y) * 0.15;
    // reticle on each eye
    float ret = min(abs(length(q - vec2(-0.5, 0.0)) - 0.12), abs(length(q - vec2(0.5, 0.0)) - 0.12));
    glass += neon2 * glow(ret, 0.006) * 0.9 * (0.6 + 0.4 * sin(uTime * 5.0));
    vec3 col = mix(base, glass, inside) + neon * rim;
    float a = max(inside, min(rim, 1.0)) * uFace;
    return vec4(col, a);
}
