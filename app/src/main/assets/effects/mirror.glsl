// @name Mirror
// @category Warp
// @desc Symmetry: mirror any half or all four quadrants.
// @option uMode "Mode" Left|Right|Top|Bottom|Quad 0
vec4 effect(vec2 uv) {
    vec2 q = uv;
    if (uMode < 0.5) q.x = q.x > 0.5 ? 1.0 - q.x : q.x;
    else if (uMode < 1.5) q.x = q.x < 0.5 ? 1.0 - q.x : q.x;
    else if (uMode < 2.5) q.y = q.y < 0.5 ? 1.0 - q.y : q.y;
    else if (uMode < 3.5) q.y = q.y > 0.5 ? 1.0 - q.y : q.y;
    else q = 0.5 - abs(q - 0.5);
    return vec4(src(q).rgb, 1.0);
}
