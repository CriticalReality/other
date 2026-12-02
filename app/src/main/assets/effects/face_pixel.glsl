// @name Face Censor
// @category Face
// @desc Pixelates only your face (privacy / meme mode).
// @face
// @param uSize "Block size" 6 60 22 1
// @param uPad "Padding" 0 0.5 0.15
vec4 effect(vec2 uv) {
    vec2 mn = uFaceRect.xy;
    vec2 mx = uFaceRect.zw;
    vec2 pad = (mx - mn) * uPad;
    mn -= pad; mx += pad;
    vec2 cell = (uSize * S()) / uResolution;
    vec2 bc = (floor(uv / cell) + 0.5) * cell;
    vec3 c = src(bc).rgb;
    float inside = step(mn.x, uv.x) * step(uv.x, mx.x) * step(mn.y, uv.y) * step(uv.y, mx.y);
    return vec4(c, inside * uFace);
}
