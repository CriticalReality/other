// @name Film Grain
// @category Color
// @desc Animated photographic grain.
// @param uAmount "Amount" 0 1 0.25
// @param uSize "Size" 1 4 1.5
vec4 effect(vec2 uv) {
    vec3 c = src(uv).rgb;
    vec2 p = floor(toPx(uv) / (uSize * S()));
    float n = hash(p + fract(uTime * 7.31) * 91.7) - 0.5;
    float l = luma(c);
    c += n * uAmount * (1.0 - abs(l - 0.5) * 1.2) * 0.5;
    return vec4(c, 1.0);
}
