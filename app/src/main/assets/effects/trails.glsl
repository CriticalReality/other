// @name Ghost Trails
// @category Motion
// @desc Motion echoes that linger and drift through colours.
// @feedback
// @param uPersist "Persistence" 0 0.97 0.8
// @param uHueDrift "Hue drift" 0 0.1 0.02
// @param uZoom "Feedback zoom" -0.02 0.02 0.004
vec4 effect(vec2 uv) {
    vec3 cur = src(uv).rgb;
    vec2 q = (uv - 0.5) * (1.0 - uZoom) + 0.5;
    vec3 p = prev(q).rgb;
    vec3 hsv = rgb2hsv(p);
    hsv.x = fract(hsv.x + uHueDrift);
    p = hsv2rgb(hsv);
    vec3 col = max(cur, p * uPersist);
    col = mix(cur, col, 0.9);
    return vec4(col, 1.0);
}
