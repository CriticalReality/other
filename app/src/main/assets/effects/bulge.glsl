// @name Fisheye
// @category Warp
// @desc Bulge (positive) or pinch (negative) lens.
// @param uStrength "Strength" -1 1 0.5
// @param uRadius "Radius" 0.1 1 0.5
// @param uCx "Centre X" 0 1 0.5
// @param uCy "Centre Y" 0 1 0.5
vec4 effect(vec2 uv) {
    vec2 asp = vec2(uResolution.x / uResolution.y, 1.0);
    vec2 c = vec2(uCx, uCy);
    vec2 d = (uv - c) * asp;
    float r = length(d) / uRadius;
    if (r < 1.0) {
        float k = uStrength > 0.0 ? mix(1.0, smoothstep(0.0, 1.0, r), uStrength) : mix(1.0, 2.0 - smoothstep(0.0, 1.0, r), -uStrength);
        d *= k;
    }
    return vec4(src(c + d / asp).rgb, 1.0);
}
