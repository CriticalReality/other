// @name Face Warp
// @category Face
// @desc Bobble head, slim face and stretched chin.
// @face
// @param uBulge "Bobble head" -0.6 0.8 0.45
// @param uSlim "Slim face" -0.4 0.5 0
// @param uChin "Long chin" -0.4 0.6 0
vec4 effect(vec2 uv) {
    vec2 l = faceLocal(uv);
    vec2 c = vec2(0.0, -0.35);
    vec2 d = l - c;
    float R = 1.9;
    float r = length(d) / R;
    float f = uFace;
    if (r < 1.0) {
        float w = 1.0 - r * r;
        d *= 1.0 - uBulge * f * w * 0.6;
        d.x *= 1.0 + uSlim * f * w * smoothstep(0.6, -0.9, d.y);
        d.y *= 1.0 - uChin * f * w * smoothstep(-0.2, -1.2, d.y);
    }
    return vec4(src(faceToUv(d + c)).rgb, 1.0);
}
