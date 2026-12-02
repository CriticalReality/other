// @name Halftone
// @category Stylize
// @desc Comic-print dots: CMY colour, mono or pop-art.
// @param uSize "Dot size" 3 30 9 1
// @param uAngle "Angle" 0 90 20
// @option uMode "Mode" Color|Mono|Pop 0
float dotLayer(vec2 p, float ang, float size, float v) {
    vec2 q = rot2(p, radians(ang));
    vec2 f = fract(q / size) - 0.5;
    float r = sqrt(clamp(v, 0.0, 1.0)) * 0.7;
    return smoothstep(r + 0.06, r - 0.06, length(f));
}
vec4 effect(vec2 uv) {
    vec2 p = toPx(uv);
    float size = uSize * S();
    vec3 c = src(uv).rgb;
    if (uMode < 0.5) {
        vec3 cmy = 1.0 - c;
        float cc = dotLayer(p, uAngle + 15.0, size, cmy.r);
        float mm = dotLayer(p, uAngle + 75.0, size, cmy.g);
        float yy = dotLayer(p, uAngle, size, cmy.b);
        vec3 ink = vec3(1.0) - vec3(cc, mm, yy);
        return vec4(ink * vec3(1.0, 0.99, 0.95), 1.0);
    }
    float d = dotLayer(p, uAngle, size, 1.0 - luma(c));
    if (uMode < 1.5) return vec4(vec3(1.0 - d) * vec3(1.0, 0.98, 0.94), 1.0);
    vec3 popBg = hsv2rgb(vec3(fract(floor(luma(c) * 3.0) * 0.33 + 0.12), 0.7, 1.0));
    return vec4(mix(popBg, vec3(0.05, 0.02, 0.1), d), 1.0);
}
