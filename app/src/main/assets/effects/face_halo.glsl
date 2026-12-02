// @name Star Crown
// @category Face
// @desc A ring of orbiting stars floating above your head.
// @face
// @param uHue "Hue" 0 1 0.13
// @param uSpeed "Orbit speed" -3 3 1
// @param uCount "Stars" 3 10 6 1
vec4 effect(vec2 uv) {
    vec2 l = faceLocal(uv);
    vec2 c = vec2(0.0, 1.75);
    vec3 col = vec3(0.0);
    float a = 0.0;
    // ring
    vec2 rp = (l - c) * vec2(1.0, 3.2);
    float ring = abs(length(rp) - 1.1);
    float rg = glow(ring, 0.03) * 0.6;
    col += hue(uHue) * rg;
    a = max(a, clamp(rg, 0.0, 1.0) * 0.8);
    for (int i = 0; i < 10; i++) {
        if (float(i) >= uCount) break;
        float ang = float(i) / uCount * 2.0 * PI + uTime * uSpeed;
        vec2 sp = c + vec2(cos(ang) * 1.1, sin(ang) * 0.34);
        float depth = 0.75 + 0.25 * sin(ang);
        float sz = 0.16 * depth;
        vec2 q = rot2(l - sp, uTime * 2.0 + float(i));
        float d = sdStar5(q, sz, 0.45);
        vec3 sc = hue(uHue + float(i) * 0.03) * 0.6 + 0.5;
        float fill = smoothstep(0.01, -0.01, d);
        float g = glow(d, 0.03) * 0.8;
        col = mix(col, sc * depth, fill) + hue(uHue) * g;
        a = max(a, max(fill, clamp(g, 0.0, 1.0)));
    }
    return vec4(col, a * uFace);
}
