// @name Data Glitch
// @category Glitch
// @desc Random block displacement, slice tearing and corrupted colour.
// @param uIntensity "Intensity" 0 1 0.5
// @param uBlock "Block size" 8 120 40 1
// @param uSpeed "Speed" 1 30 12 1
vec4 effect(vec2 uv) {
    float t = floor(uTime * uSpeed);
    vec2 cell = (vec2(uBlock * 2.5, uBlock) * S()) / uResolution;
    vec2 bid = floor(uv / cell);
    float r = hash(bid + t);
    float on = step(1.0 - uIntensity * 0.35, r);
    float slice = step(1.0 - uIntensity * 0.15, hash(vec2(floor(uv.y * 40.0), t)));
    vec2 off = (vec2(hash(bid + t + 3.1), hash(bid + t + 7.7)) - 0.5) * 0.12 * on;
    off.x += (hash(vec2(t, floor(uv.y * 40.0))) - 0.5) * 0.2 * slice;
    vec2 q = uv + off;
    vec3 col = vec3(src(q + vec2(0.01, 0.0) * on).r, src(q).g, src(q - vec2(0.01, 0.0) * on).b);
    if (on > 0.5 && hash(bid + t + 1.3) > 0.7) col = 1.0 - col;
    if (on > 0.5 && hash(bid + t + 2.9) > 0.8) col = floor(col * 3.0) / 3.0 * vec3(0.4, 1.2, 1.4);
    return vec4(col, 1.0);
}
