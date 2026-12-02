// @name Laser Eyes
// @category Face
// @desc Crackling energy beams fired from both eyes.
// @face
// @param uHue "Hue" 0 1 0.0
// @param uLength "Beam length" 1 20 8
// @param uAngle "Aim" -1.5 1.5 0.5
vec4 effect(vec2 uv) {
    vec2 l = faceLocal(uv);
    vec2 aim = vec2(sin(uAngle), -cos(uAngle));
    float flick = 0.8 + 0.2 * sin(uTime * 40.0) + 0.1 * hash(vec2(floor(uTime * 30.0), 1.0));
    float dmin = 1.0e3;
    float along = 0.0;
    for (int i = 0; i < 2; i++) {
        vec2 e = vec2(i == 0 ? -0.5 : 0.5, 0.0);
        vec2 b = e + aim * uLength;
        float d = sdSegment(l, e, b);
        float t = clamp(dot(l - e, aim) / uLength, 0.0, 1.0);
        float wob = (noise(vec2(t * 30.0 - uTime * 20.0, float(i))) - 0.5) * 0.04;
        d = abs(d + wob);
        if (d < dmin) { dmin = d; along = t; }
    }
    float w = 0.05 + along * 0.18;
    vec3 c = hue(uHue);
    float core = smoothstep(w * 0.35, 0.0, dmin);
    float halo = glow(dmin, w * 0.4) * (1.0 - along * 0.5);
    float eyes = glow(min(length(l - vec2(-0.5, 0.0)), length(l - vec2(0.5, 0.0))) - 0.05, 0.05);
    vec3 col = c * halo * 1.5 + vec3(1.0) * core + c * eyes;
    float a = clamp(halo + core + eyes, 0.0, 1.0) * flick * uFace;
    return vec4(col, a);
}
