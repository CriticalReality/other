// @name Paint Flatten
// @category Stylize
// @desc Kuwahara oil-paint filter. Great under Pixel Roto for a hand-painted rotoscope look.
// @param uRadius "Radius" 1 8 3
// @param uSat "Vividness" 0 2 1.1
void quadStats(vec2 uv, vec2 dir, vec2 st, out vec3 mean, out float var) {
    vec3 s = vec3(0.0);
    vec3 s2 = vec3(0.0);
    for (int j = 0; j < 4; j++) {
        for (int i = 0; i < 4; i++) {
            vec3 c = src(uv + vec2(float(i), float(j)) * dir * st).rgb;
            s += c;
            s2 += c * c;
        }
    }
    mean = s / 16.0;
    vec3 v = abs(s2 / 16.0 - mean * mean);
    var = v.r + v.g + v.b;
}
vec4 effect(vec2 uv) {
    vec2 st = px() * uRadius * S() / 3.0;
    vec3 m0; vec3 m1; vec3 m2; vec3 m3;
    float v0; float v1; float v2; float v3;
    quadStats(uv, vec2(-1.0, -1.0), st, m0, v0);
    quadStats(uv, vec2( 1.0, -1.0), st, m1, v1);
    quadStats(uv, vec2(-1.0,  1.0), st, m2, v2);
    quadStats(uv, vec2( 1.0,  1.0), st, m3, v3);
    vec3 c = m0; float mv = v0;
    if (v1 < mv) { mv = v1; c = m1; }
    if (v2 < mv) { mv = v2; c = m2; }
    if (v3 < mv) { mv = v3; c = m3; }
    vec3 hsv = rgb2hsv(clamp(c, 0.0, 1.0));
    hsv.y = clamp(hsv.y * uSat, 0.0, 1.0);
    return vec4(hsv2rgb(hsv), 1.0);
}
