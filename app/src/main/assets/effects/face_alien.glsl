// @name Alien
// @category Face
// @desc Green skin, huge glossy eyes and a taller head.
// @face
// @param uHue "Skin hue" 0 1 0.33
// @param uEyes "Eye size" 0 1 0.7
// @param uHead "Head" 0 1 0.5
vec4 effect(vec2 uv) {
    vec2 l = faceLocal(uv);
    // stretch the cranium upward
    vec2 q = l;
    float up = smoothstep(-0.3, 1.8, q.y) * smoothstep(2.6, 1.2, q.y) * smoothstep(1.6, 0.4, abs(q.x));
    q.y -= up * 0.45 * uHead * uFace;
    q.x *= 1.0 + up * 0.2 * uHead * uFace;
    vec3 base = src(faceToUv(q)).rgb;
    // skin mask (ellipse around the face)
    float skin = smoothstep(1.05, 0.85, length((l - vec2(0.0, -0.1)) * vec2(0.85, 0.62)));
    vec3 hsv = rgb2hsv(base);
    vec3 green = hsv2rgb(vec3(uHue, 0.55, hsv.z * 1.1));
    vec3 col = mix(base, green, skin * 0.85 * uFace);
    // almond eyes
    for (int i = 0; i < 2; i++) {
        float s = i == 0 ? -1.0 : 1.0;
        vec2 e = l - vec2(0.48 * s, -0.02);
        e = rot2(e, -0.45 * s);
        float sz = 0.15 + 0.2 * uEyes;
        float d = length(e * vec2(1.0, 1.7)) - sz;
        float m = smoothstep(0.01, -0.01, d) * uFace;
        float shine = smoothstep(0.05, 0.0, length(e - vec2(-0.05 * s, 0.05)) - 0.0) * 0.8;
        col = mix(col, vec3(0.02, 0.02, 0.04) + shine, m);
    }
    return vec4(col, 1.0);
}
