// @name Big Eyes
// @category Face
// @desc Cartoon-sized eyes that track your face.
// @face
// @param uStrength "Strength" 0 0.7 0.4
// @param uSize "Size" 0.2 0.7 0.42
vec2 magnify(vec2 p, vec2 eye, float r, float k) {
    vec2 d = p - eye;
    float dist = length(d);
    if (dist < r) {
        float x = dist / r;
        d *= 1.0 - k * (1.0 - x * x);
    }
    return eye + d;
}
vec4 effect(vec2 uv) {
    float r = eyeDistPx() * uSize;
    float k = uStrength * uFace;
    vec2 p = toPx(uv);
    p = magnify(p, toPx(uEyeL), r, k);
    p = magnify(p, toPx(uEyeR), r, k);
    return vec4(src(toUv(p)).rgb, 1.0);
}
