// @name Pixelate
// @category Stylize
// @desc Chunky blocks, round LED dots or plastic bricks.
// @param uSize "Block size" 2 48 10 1
// @option uShape "Shape" Square|Dots|Bricks 0
vec4 effect(vec2 uv) {
    vec2 cell = (uSize * S()) / uResolution;
    vec2 bid = floor(uv / cell);
    vec2 bc = (bid + 0.5) * cell;
    vec3 c = src(bc).rgb;
    vec2 f = fract(uv / cell) - 0.5;
    if (uShape > 0.5 && uShape < 1.5) {
        float d = length(f);
        c *= smoothstep(0.5, 0.42, d);
    } else if (uShape > 1.5) {
        float d = length(f);
        float stud = smoothstep(0.3, 0.27, d);
        float rim = smoothstep(0.27, 0.3, d) * smoothstep(0.34, 0.3, d);
        float lightSide = dot(normalize(f + 1.0e-4), vec2(-0.7, 0.7));
        c *= 1.0 + stud * 0.08 + rim * lightSide * 0.35;
        float edge = max(abs(f.x), abs(f.y));
        c *= mix(1.0, 0.75, smoothstep(0.44, 0.5, edge));
    }
    return vec4(c, 1.0);
}
