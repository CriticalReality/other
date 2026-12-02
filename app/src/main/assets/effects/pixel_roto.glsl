// @name Pixel Roto
// @category Stylize
// @desc Rotoscoped pixel art: flattened cel colors, inked outlines, palette + dither, temporal anti-boil.
// @feedback
// @param uPixel "Pixel size" 2 32 6 1
// @option uPalette "Palette" Auto|Neon|Pocket|Retro16|Sunset|Mono|Arcade 0
// @param uLevels "Auto levels" 2 12 5 1
// @param uFlat "Flatten" 0 1 0.7
// @param uEdge "Ink sensitivity" 0 1 0.45
// @param uOutline "Ink strength" 0 1 1
// @param uDither "Dither" 0 1 0.25
// @param uSat "Saturation" 0 2 1.25
// @param uStable "Anti-boil" 0 1 0.5

float palSize(float p) {
    if (p < 1.5) return 8.0;
    if (p < 2.5) return 4.0;
    if (p < 3.5) return 16.0;
    if (p < 4.5) return 6.0;
    if (p < 5.5) return 4.0;
    if (p < 6.5) return 12.0;
    return 4.0;
}
vec3 palColor(float p, float i) {
    if (p < 1.5) {
        if (i < 0.5) return vec3(0.043, 0.031, 0.125);
        if (i < 1.5) return vec3(0.165, 0.106, 0.369);
        if (i < 2.5) return vec3(1.000, 0.180, 0.533);
        if (i < 3.5) return vec3(1.000, 0.620, 0.239);
        if (i < 4.5) return vec3(1.000, 0.902, 0.420);
        if (i < 5.5) return vec3(0.239, 0.961, 1.000);
        if (i < 6.5) return vec3(0.176, 0.549, 1.000);
        if (i < 7.5) return vec3(0.957, 0.941, 1.000);
        return vec3(0.957, 0.941, 1.000);
    }
    if (p < 2.5) {
        if (i < 0.5) return vec3(0.059, 0.122, 0.071);
        if (i < 1.5) return vec3(0.184, 0.353, 0.173);
        if (i < 2.5) return vec3(0.486, 0.639, 0.290);
        if (i < 3.5) return vec3(0.831, 0.902, 0.647);
        return vec3(0.831, 0.902, 0.647);
    }
    if (p < 3.5) {
        if (i < 0.5) return vec3(0.063, 0.063, 0.094);
        if (i < 1.5) return vec3(0.227, 0.184, 0.290);
        if (i < 2.5) return vec3(0.420, 0.243, 0.243);
        if (i < 3.5) return vec3(0.710, 0.325, 0.235);
        if (i < 4.5) return vec3(0.878, 0.545, 0.290);
        if (i < 5.5) return vec3(0.949, 0.820, 0.420);
        if (i < 6.5) return vec3(0.965, 0.941, 0.878);
        if (i < 7.5) return vec3(0.612, 0.769, 0.388);
        if (i < 8.5) return vec3(0.247, 0.561, 0.333);
        if (i < 9.5) return vec3(0.141, 0.345, 0.361);
        if (i < 10.5) return vec3(0.184, 0.455, 0.753);
        if (i < 11.5) return vec3(0.475, 0.722, 0.941);
        if (i < 12.5) return vec3(0.604, 0.357, 0.820);
        if (i < 13.5) return vec3(0.878, 0.353, 0.604);
        if (i < 14.5) return vec3(0.541, 0.541, 0.541);
        if (i < 15.5) return vec3(0.784, 0.706, 0.627);
        return vec3(0.784, 0.706, 0.627);
    }
    if (p < 4.5) {
        if (i < 0.5) return vec3(0.102, 0.063, 0.200);
        if (i < 1.5) return vec3(0.357, 0.165, 0.431);
        if (i < 2.5) return vec3(0.761, 0.255, 0.420);
        if (i < 3.5) return vec3(0.949, 0.471, 0.361);
        if (i < 4.5) return vec3(0.969, 0.784, 0.451);
        if (i < 5.5) return vec3(1.000, 0.957, 0.839);
        return vec3(1.000, 0.957, 0.839);
    }
    if (p < 5.5) {
        if (i < 0.5) return vec3(0.067, 0.067, 0.067);
        if (i < 1.5) return vec3(0.333, 0.333, 0.333);
        if (i < 2.5) return vec3(0.667, 0.667, 0.667);
        if (i < 3.5) return vec3(0.941, 0.941, 0.941);
        return vec3(0.941, 0.941, 0.941);
    }
    if (p < 6.5) {
        if (i < 0.5) return vec3(0.000, 0.000, 0.000);
        if (i < 1.5) return vec3(0.110, 0.110, 0.235);
        if (i < 2.5) return vec3(1.000, 0.000, 0.302);
        if (i < 3.5) return vec3(1.000, 0.639, 0.000);
        if (i < 4.5) return vec3(1.000, 0.941, 0.141);
        if (i < 5.5) return vec3(0.000, 0.894, 0.212);
        if (i < 6.5) return vec3(0.161, 0.678, 1.000);
        if (i < 7.5) return vec3(0.514, 0.463, 0.612);
        if (i < 8.5) return vec3(1.000, 0.800, 0.667);
        if (i < 9.5) return vec3(1.000, 1.000, 1.000);
        if (i < 10.5) return vec3(0.494, 0.145, 0.325);
        if (i < 11.5) return vec3(0.000, 0.529, 0.318);
        return vec3(0.000, 0.529, 0.318);
    }
    return vec3(0.0);
}

vec3 nearestPal(vec3 c, float p) {
    float n = palSize(p);
    vec3 best = vec3(0.0);
    float bd = 1.0e9;
    for (int i = 0; i < 16; i++) {
        if (float(i) >= n) break;
        vec3 q = palColor(p, float(i));
        vec3 d = c - q;
        // weighted distance roughly matching perception
        float dist = dot(d * d, vec3(0.30, 0.59, 0.11)) + 0.25 * abs(luma(c) - luma(q));
        if (dist < bd) { bd = dist; best = q; }
    }
    return best;
}

vec3 darkestPal(float p) {
    float n = palSize(p);
    vec3 best = vec3(1.0);
    for (int i = 0; i < 16; i++) {
        if (float(i) >= n) break;
        vec3 q = palColor(p, float(i));
        if (luma(q) < luma(best)) best = q;
    }
    return best;
}

vec3 quantize(vec3 c, vec2 bid) {
    float d = (bayer4(bid) - 0.5) * uDither;
    if (uPalette < 0.5) {
        float lv = max(uLevels - 1.0, 1.0);
        return floor(c * lv + 0.5 + d) / lv;
    }
    return nearestPal(c + d * 0.2, uPalette);
}

vec4 effect(vec2 uv) {
    vec2 cell = (uPixel * S()) / uResolution;
    vec2 bid = floor(uv / cell);
    vec2 bc = (bid + 0.5) * cell;

    // block average (5 taps) - kills sensor noise / shimmer
    vec3 c = src(bc).rgb * 0.4
           + src(bc + cell * vec2(-0.3, -0.3)).rgb * 0.15
           + src(bc + cell * vec2( 0.3, -0.3)).rgb * 0.15
           + src(bc + cell * vec2(-0.3,  0.3)).rgb * 0.15
           + src(bc + cell * vec2( 0.3,  0.3)).rgb * 0.15;

    // bilateral flatten across neighbouring blocks -> cel-like regions
    vec3 acc = c;
    float wsum = 1.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            if (x == 0 && y == 0) continue;
            vec3 n = src(bc + vec2(float(x), float(y)) * cell).rgb;
            vec3 dd = n - c;
            float w = exp(-dot(dd, dd) * 40.0);
            acc += n * w;
            wsum += w;
        }
    }
    c = mix(c, acc / wsum, uFlat);

    // saturation / punch
    vec3 hsv = rgb2hsv(clamp(c, 0.0, 1.0));
    hsv.y = clamp(hsv.y * uSat, 0.0, 1.0);
    c = hsv2rgb(hsv);

    vec3 q = quantize(c, bid);

    // anti-boil: keep last frame's colour unless the new one is clearly better
    vec3 pc = prev(bc).rgb;
    float keep = step(distance(c, pc), distance(c, q) + uStable * 0.12);
    q = mix(q, pc, keep * step(0.01, uStable));

    // ink lines from block-resolution edges
    float e = sobel(bc, cell);
    float t = mix(0.9, 0.08, uEdge);
    float ink = smoothstep(t, t * 1.25, e) * uOutline;
    vec3 inkCol = uPalette < 0.5 ? c * 0.12 : darkestPal(uPalette);
    q = mix(q, inkCol, ink);

    return vec4(q, 1.0);
}
