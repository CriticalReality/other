// @name Neon Fox
// @category Face
// @desc Glowing fox ears, whiskers and nose that follow your head.
// @face
// @param uHue "Hue" 0 1 0.9
// @param uGlowAmt "Glow" 0 2 1
// @param uWiggle "Wiggle" 0 1 0.5
vec4 effect(vec2 uv) {
    vec2 l = faceLocal(uv);
    float t = uTime;
    float wig = sin(t * 3.0) * 0.08 * uWiggle;
    vec2 lp = l - vec2(-0.95, 1.25);
    lp = rot2(lp, 0.35 + wig);
    vec2 rp = l - vec2(0.95, 1.25);
    rp = rot2(rp, -0.35 - wig);
    float earL = sdTriangle(lp, vec2(-0.42, -0.3), vec2(0.42, -0.3), vec2(0.0, 0.95));
    float earR = sdTriangle(rp, vec2(-0.42, -0.3), vec2(0.42, -0.3), vec2(0.0, 0.95));
    float innerL = sdTriangle(lp, vec2(-0.22, -0.18), vec2(0.22, -0.18), vec2(0.0, 0.6));
    float innerR = sdTriangle(rp, vec2(-0.22, -0.18), vec2(0.22, -0.18), vec2(0.0, 0.6));
    float ear = min(earL, earR);
    float inner = min(innerL, innerR);
    vec3 c1 = hue(uHue);
    vec3 c2 = hue(uHue + 0.1);
    vec3 col = vec3(0.0);
    float a = 0.0;
    float fill = smoothstep(0.02, -0.02, ear);
    col += mix(c1 * 0.35, c2 * 0.9, smoothstep(0.02, -0.02, inner)) * fill;
    a = max(a, fill * 0.9);
    float rim = glow(abs(ear), 0.02) * uGlowAmt;
    col += c1 * rim;
    a = max(a, clamp(rim, 0.0, 1.0));
    // nose
    float nose = length((l - vec2(0.0, -0.58)) * vec2(1.0, 1.4)) - 0.09;
    float nf = smoothstep(0.01, -0.01, nose);
    col = mix(col, c1 * 0.6 + 0.4, nf);
    a = max(a, nf);
    // whiskers
    float wk = 1.0e3;
    for (int i = 0; i < 3; i++) {
        float fi = float(i) - 1.0;
        wk = min(wk, sdSegment(l, vec2(0.28, -0.72 + fi * 0.08), vec2(1.15, -0.62 + fi * 0.2 + wig)));
        wk = min(wk, sdSegment(l, vec2(-0.28, -0.72 + fi * 0.08), vec2(-1.15, -0.62 + fi * 0.2 - wig)));
    }
    float wg = glow(wk, 0.008) * uGlowAmt * 0.8;
    col += c2 * wg;
    a = max(a, clamp(wg, 0.0, 1.0));
    return vec4(col, a * uFace);
}
