// @name Bloom Glow
// @category Light
// @desc Bright areas bleed soft light.
// @param uThreshold "Threshold" 0 1 0.6
// @param uIntensity "Intensity" 0 3 1.2
// @param uRadius "Radius" 1 20 8
vec4 effect(vec2 uv) {
    vec3 c = src(uv).rgb;
    vec3 acc = vec3(0.0);
    float tot = 0.0;
    for (int i = 0; i < 16; i++) {
        float a = float(i) * 2.39996;
        float r = sqrt(float(i) + 0.5) / 4.0;
        vec2 o = vec2(cos(a), sin(a)) * r * uRadius * S() * 3.0 * px();
        vec3 s = src(uv + o).rgb;
        float w = 1.0 - r * 0.6;
        acc += max(s - uThreshold, 0.0) * w;
        tot += w;
    }
    vec3 bloom = acc / tot / max(1.0 - uThreshold, 0.05);
    return vec4(c + bloom * uIntensity, 1.0);
}
