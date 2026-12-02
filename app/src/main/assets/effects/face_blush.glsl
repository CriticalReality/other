// @name Sparkle Blush
// @category Face
// @desc Soft glowing cheeks with twinkling sparkles.
// @face
// @param uHue "Hue" 0 1 0.95
// @param uAmount "Blush" 0 1 0.55
// @param uSparkle "Sparkles" 0 1 0.7
vec4 effect(vec2 uv) {
    vec2 l = faceLocal(uv);
    float cl = length((l - vec2(-0.72, -0.55)) * vec2(1.0, 1.5));
    float cr = length((l - vec2(0.72, -0.55)) * vec2(1.0, 1.5));
    float blush = smoothstep(0.38, 0.0, min(cl, cr)) * uAmount;
    vec3 col = hsv2rgb(vec3(uHue, 0.55, 1.0));
    float sp = 0.0;
    for (int i = 0; i < 8; i++) {
        float fi = float(i);
        vec2 p = vec2(hash(vec2(fi, 1.0)) * 3.0 - 1.5, hash(vec2(fi, 2.0)) * 2.4 - 1.0);
        float tw = pow(max(sin(uTime * (2.0 + hash(vec2(fi, 3.0)) * 3.0) + fi * 7.0), 0.0), 6.0);
        vec2 d = abs(l - p);
        float s = glow(min(d.x * 8.0 + d.y, d.y * 8.0 + d.x) * 0.1, 0.004) + glow(length(l - p), 0.01);
        sp += s * tw;
    }
    sp *= uSparkle;
    vec3 outc = col * blush + vec3(1.0, 0.95, 1.0) * sp;
    return vec4(src(uv).rgb * (1.0 - blush * 0.3) + outc, clamp(blush + sp, 0.0, 1.0) * uFace);
}
