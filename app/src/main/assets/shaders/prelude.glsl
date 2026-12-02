// ===== NeonCam effect prelude (GLSL ES 1.00) =====
// Everything here is available to every effect / plugin.
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif

varying vec2 vUv;               // 0..1, origin bottom-left, image is upright
uniform sampler2D uInput;       // output of the layer below
uniform sampler2D uPrev;        // this layer's previous frame (only if @feedback)
uniform vec2  uResolution;      // processing size in pixels
uniform float uTime;            // seconds since start
uniform float uOpacity;         // layer opacity 0..1
uniform float uBlend;           // blend mode index

// Face tracking (only meaningful if the effect declares @face)
uniform float uFace;            // 0..1 presence (fades in/out)
uniform vec4  uFaceRect;        // minX, minY, maxX, maxY in uv
uniform vec2  uEyeL;            // eye on the left of the image (uv)
uniform vec2  uEyeR;            // eye on the right of the image (uv)
uniform vec2  uNose;            // nose base (uv)
uniform vec2  uMouth;           // mouth bottom (uv)

const float PI = 3.14159265;

vec4  src(vec2 uv)  { return texture2D(uInput, uv); }
vec4  prev(vec2 uv) { return texture2D(uPrev, uv); }
vec2  px()          { return 1.0 / uResolution; }
// resolution scale: lets "pixel" sized params look the same at any quality
float S()           { return max(uResolution.x, uResolution.y) / 960.0; }
float luma(vec3 c)  { return dot(c, vec3(0.299, 0.587, 0.114)); }

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}
float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

vec3 rgb2hsv(vec3 c) {
    vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
    vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
    vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
    float d = q.x - min(q.w, q.y);
    float e = 1.0e-10;
    return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
}
vec3 hsv2rgb(vec3 c) {
    vec3 p = abs(fract(c.xxx + vec3(1.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);
    return c.z * mix(vec3(1.0), clamp(p - 1.0, 0.0, 1.0), c.y);
}
vec3 hue(float h) { return hsv2rgb(vec3(h, 1.0, 1.0)); }

// ordered dither thresholds in 0..1
float bayer2(vec2 a) { a = floor(a); return fract(a.x / 2.0 + a.y * a.y * 0.75); }
float bayer4(vec2 a) { return bayer2(0.5 * a) * 0.25 + bayer2(a); }
float bayer8(vec2 a) { return bayer4(0.5 * a) * 0.25 + bayer2(a); }

vec2 rot2(vec2 p, float a) { float s = sin(a); float c = cos(a); return vec2(c * p.x - s * p.y, s * p.x + c * p.y); }
vec2 toPx(vec2 uv) { return uv * uResolution; }
vec2 toUv(vec2 p)  { return p / uResolution; }

// Sobel edge magnitude on luma with sample spacing d (uv)
float sobel(vec2 uv, vec2 d) {
    float tl = luma(src(uv + d * vec2(-1.0,  1.0)).rgb);
    float t  = luma(src(uv + d * vec2( 0.0,  1.0)).rgb);
    float tr = luma(src(uv + d * vec2( 1.0,  1.0)).rgb);
    float l  = luma(src(uv + d * vec2(-1.0,  0.0)).rgb);
    float r  = luma(src(uv + d * vec2( 1.0,  0.0)).rgb);
    float bl = luma(src(uv + d * vec2(-1.0, -1.0)).rgb);
    float b  = luma(src(uv + d * vec2( 0.0, -1.0)).rgb);
    float br = luma(src(uv + d * vec2( 1.0, -1.0)).rgb);
    float gx = (tr + 2.0 * r + br) - (tl + 2.0 * l + bl);
    float gy = (tl + 2.0 * t + tr) - (bl + 2.0 * b + br);
    return length(vec2(gx, gy));
}

// ---- face helpers ----
vec2  faceCenter() { return (uEyeL + uEyeR) * 0.5; }
float eyeDistPx()  { return max(length(toPx(uEyeR) - toPx(uEyeL)), 1.0); }
float faceAngle()  { vec2 d = toPx(uEyeR) - toPx(uEyeL); return atan(d.y, d.x); }
// Face-local space: origin between the eyes, 1 unit = eye distance,
// +x toward the right eye, +y toward the top of the head.
// Eyes at (+-0.5, 0), nose ~(0,-0.6), mouth ~(0,-1.1), forehead top ~(0, 1.0)
vec2 faceLocal(vec2 uv) {
    vec2 d = toPx(uv) - toPx(faceCenter());
    return rot2(d, -faceAngle()) / eyeDistPx();
}
// inverse of faceLocal
vec2 faceToUv(vec2 l) {
    return toUv(toPx(faceCenter()) + rot2(l * eyeDistPx(), faceAngle()));
}

// SDF helpers (face-local units)
float sdSegment(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a; vec2 ba = b - a;
    float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
    return length(pa - ba * h);
}
float sdTriangle(vec2 p, vec2 a, vec2 b, vec2 c) {
    vec2 e0 = b - a; vec2 e1 = c - b; vec2 e2 = a - c;
    vec2 v0 = p - a; vec2 v1 = p - b; vec2 v2 = p - c;
    vec2 pq0 = v0 - e0 * clamp(dot(v0, e0) / dot(e0, e0), 0.0, 1.0);
    vec2 pq1 = v1 - e1 * clamp(dot(v1, e1) / dot(e1, e1), 0.0, 1.0);
    vec2 pq2 = v2 - e2 * clamp(dot(v2, e2) / dot(e2, e2), 0.0, 1.0);
    float s = sign(e0.x * e2.y - e0.y * e2.x);
    vec2 d = min(min(vec2(dot(pq0, pq0), s * (v0.x * e0.y - v0.y * e0.x)),
                     vec2(dot(pq1, pq1), s * (v1.x * e1.y - v1.y * e1.x))),
                     vec2(dot(pq2, pq2), s * (v2.x * e2.y - v2.y * e2.x)));
    return -sqrt(d.x) * sign(d.y);
}
float sdStar5(vec2 p, float r, float rf) {
    vec2 k1 = vec2(0.809016994375, -0.587785252292);
    vec2 k2 = vec2(-k1.x, k1.y);
    p.x = abs(p.x);
    p -= 2.0 * max(dot(k1, p), 0.0) * k1;
    p -= 2.0 * max(dot(k2, p), 0.0) * k2;
    p.x = abs(p.x);
    p.y -= r;
    vec2 ba = rf * vec2(-k1.y, k1.x) - vec2(0.0, 1.0);
    float h = clamp(dot(p, ba) / dot(ba, ba), 0.0, r);
    return length(p - ba * h) * sign(p.y * ba.x - p.x * ba.y);
}
// glow falloff for an SDF distance
float glow(float d, float w) { return w / (w + max(d, 0.0)); }

// ===== end prelude =====
