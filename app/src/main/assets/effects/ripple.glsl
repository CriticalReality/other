// @name Liquid Ripple
// @category Warp
// @desc Rippling water distortion.
// @param uAmp "Amplitude" 0 1 0.35
// @param uFreq "Frequency" 5 80 30
// @param uSpeed "Speed" 0 10 3
vec4 effect(vec2 uv) {
    vec2 asp = vec2(uResolution.x / uResolution.y, 1.0);
    vec2 d = (uv - 0.5) * asp;
    float r = length(d);
    float w = sin(r * uFreq - uTime * uSpeed) * 0.01 * uAmp;
    w += sin(uv.y * uFreq * 0.5 + uTime * uSpeed * 0.7) * 0.004 * uAmp;
    vec2 q = uv + normalize(d + 1.0e-5) * w / asp;
    vec3 col = src(q).rgb;
    col += vec3(0.6, 0.9, 1.0) * max(w * 25.0, 0.0) * uAmp;
    return vec4(col, 1.0);
}
