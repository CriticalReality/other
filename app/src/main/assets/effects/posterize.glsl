// @name Posterize
// @category Color
// @desc Reduces each channel to a few levels.
// @param uLevels "Levels" 2 16 4 1
vec4 effect(vec2 uv) {
    float n = max(uLevels - 1.0, 1.0);
    return vec4(floor(src(uv).rgb * n + 0.5) / n, 1.0);
}
