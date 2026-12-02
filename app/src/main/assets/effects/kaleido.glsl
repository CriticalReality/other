// @name Kaleidoscope
// @category Warp
// @desc Mirrored radial segments that slowly rotate.
// @param uSegments "Segments" 2 16 6 1
// @param uSpin "Spin" -1 1 0.1
// @param uZoom "Zoom" 0.3 2 1
vec4 effect(vec2 uv) {
    vec2 p = (uv - 0.5) * vec2(uResolution.x / uResolution.y, 1.0);
    float r = length(p) / uZoom;
    float a = atan(p.y, p.x) + uTime * uSpin;
    float seg = 2.0 * PI / uSegments;
    a = mod(a, seg);
    a = abs(a - seg * 0.5);
    vec2 q = vec2(cos(a), sin(a)) * r;
    q.x /= uResolution.x / uResolution.y;
    q = q + 0.5;
    q = abs(fract(q * 0.5) * 2.0 - 1.0); // mirror-repeat
    return vec4(src(q).rgb, 1.0);
}
