// @name RGB Split
// @category Glitch
// @desc Chromatic aberration with optional pulsing.
// @param uAmount "Amount" 0 30 6
// @param uAngle "Angle" 0 360 0
// @param uPulse "Pulse" 0 1 0.3
vec4 effect(vec2 uv) {
    float a = radians(uAngle);
    float amt = uAmount * S() * (1.0 + uPulse * sin(uTime * 6.0) * 0.8);
    vec2 d = vec2(cos(a), sin(a)) * amt * px();
    return vec4(src(uv + d).r, src(uv).g, src(uv - d).b, 1.0);
}
