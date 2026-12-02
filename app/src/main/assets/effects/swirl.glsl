// @name Swirl
// @category Warp
// @desc Twists the image around the centre.
// @param uAngle "Twist" -10 10 3
// @param uRadius "Radius" 0.1 1 0.45
// @param uWobble "Animate" 0 1 0.3
vec4 effect(vec2 uv) {
    vec2 asp = vec2(uResolution.x / uResolution.y, 1.0);
    vec2 d = (uv - 0.5) * asp;
    float r = length(d) / uRadius;
    float k = smoothstep(1.0, 0.0, r);
    float a = uAngle * k * k * (1.0 + uWobble * sin(uTime * 1.5));
    d = rot2(d, a);
    return vec4(src(d / asp + 0.5).rgb, 1.0);
}
