// @name VHS Tape
// @category Retro
// @desc Tracking wobble, chroma bleed, tape noise and a rolling band.
// @param uWobble "Wobble" 0 1 0.4
// @param uBleed "Colour bleed" 0 1 0.5
// @param uNoise "Noise" 0 1 0.35
vec4 effect(vec2 uv) {
    float t = uTime;
    float line = floor(uv.y * uResolution.y / (2.0 * S()));
    float wob = (noise(vec2(line * 0.05, t * 4.0)) - 0.5) * 0.006 * uWobble;
    float band = smoothstep(0.0, 0.03, abs(fract(uv.y - t * 0.12) - 0.5) - 0.44);
    wob += (1.0 - band) * 0.02 * uWobble * (hash(vec2(line, floor(t * 30.0))) - 0.5);
    vec2 q = vec2(uv.x + wob, uv.y);
    float b = 0.008 * uBleed;
    vec3 col;
    col.r = src(q + vec2(b, 0.0)).r;
    col.g = src(q).g;
    col.b = src(q - vec2(b, 0.0)).b;
    vec3 soft = (src(q + vec2(b * 2.0, 0.0)).rgb + src(q - vec2(b * 2.0, 0.0)).rgb) * 0.5;
    float y = luma(col);
    col = mix(col, vec3(y) + (soft - vec3(luma(soft))), 0.5 * uBleed);
    float n = hash(vec2(toPx(uv).x * 0.5, line + floor(t * 50.0)));
    col += (n - 0.5) * 0.25 * uNoise;
    col += (1.0 - band) * 0.15 * uNoise * hash(vec2(uv.x * 80.0, t));
    col *= 0.9 + 0.1 * sin(uv.y * uResolution.y * 1.5);
    col = mix(col, col * vec3(1.05, 0.95, 1.08), 0.5);
    return vec4(col, 1.0);
}
