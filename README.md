# NeonCam

A camera app for Android with stackable shader effects (OBS-style layers), face-tracked filters,
a pixel-art rotoscope filter and a plugin system. The UI has a futuristic HUD look.

## Get the APK (no Android Studio needed)
1. Create a new GitHub repo and push this folder to it.
2. GitHub Actions runs **Build APK** on its own (Actions tab). It takes about 5 minutes.
3. Open the finished run and download the **NeonCam-apk** artifact. It contains `app-debug.apk` and `app-release.apk`.
4. Copy one APK to your phone and install it (allow "install unknown apps").

You can also open the folder in Android Studio and press Run.

> Each CI run signs the APK with a new debug key. If an update won't install over the previous version, uninstall the old one first.

## Controls
| Action | How |
|---|---|
| Take a photo | In PHOTO mode, tap the shutter or press either volume key. Photos go to `Pictures/NeonCam` |
| Record video | Switch to VIDEO and tap the shutter to start or stop, or long-press the shutter in any mode. Videos (MP4, H.264 + AAC audio, with filters applied) go to `Movies/NeonCam` |
| Next / previous scene | Swipe left or right on the camera |
| Flip camera | Double-tap, or the FLIP button |
| Zoom | Pinch |
| Edit the stack | LAYERS: show or hide (◉), reorder (▲▼), delete (✕), tap a layer to edit its blend mode, opacity and params, or to duplicate it |
| Add an effect | FX + (has search) |
| Save the stack as a scene | LAYERS → SAVE, or SCENES → SAVE CURRENT |

## Recording
The app records exactly what you see, with every layer applied. It renders each frame a second time into a hardware H.264 encoder and records microphone audio as AAC. The first time you record, it asks for mic permission; if you say no, it records without sound. Video resolution follows the Quality setting. If your phone rejects 1440p encoding, choose a lower quality. Recording stops automatically when you leave the app.

## How the pipeline works
`camera → orient/mirror → layer 1 → layer 2 → … → screen`

Every layer is one GLSL fragment pass. The layers take turns rendering into two framebuffers.
Each layer has its own **opacity** and **blend mode**: Normal, Add, Multiply, Screen, Overlay,
Difference, Lighten or Darken. If an effect returns alpha, that alpha masks the layer, which is
how the face stickers sit on top of the image. Effects marked `@feedback` also get the frame they
produced last time (`prev(uv)`). Ghost Trails and Pixel Roto's anti-boil use this.

## Built-in effects (42)
- **Stylize:** Pixel Roto ★, Pixelate, Paint Flatten (Kuwahara), Cel Shade, Pencil Sketch, Halftone, Terminal ASCII, Neon Edges, 1-Bit Dither
- **Face (ML Kit tracking):** Big Eyes, Face Warp (bobble head, slim, chin), Cyber Visor, Neon Fox, Laser Eyes, Star Crown, Sparkle Blush, Face Censor, Alien, Hologram Face
- **Color:** Adjust, Hue Cycle, Duotone, Thermal, Night Vision, Film Grade, Vignette, Film Grain, Posterize, Classic, Color Pop
- **Retro / Glitch / Warp / Motion / Light:** CRT Monitor, VHS Tape, RGB Split, Data Glitch, Kaleidoscope, Mirror, Fisheye, Swirl, Liquid Ripple, Ghost Trails, Bloom Glow, Light Leak

### Pixel Roto
Pixel Roto does these steps in order:
1. Averages each pixel block, which removes sensor shimmer.
2. Applies a bilateral "flatten" across neighboring blocks, so areas turn into flat cel-shaded regions.
3. Boosts saturation.
4. Quantizes colors, either automatically or to a palette (Neon, Pocket, Retro16, Sunset, Mono, Arcade), with optional Bayer dither.
5. Draws ink outlines found by edge detection at block resolution.
6. Keeps colors from flickering between frames ("anti-boil"). If a pixel's color from the last frame is still close enough, it stays.

For the most hand-painted look, put **Paint Flatten** under it. The *Pixel Roto* scene is set up that way.

## Writing plugins
A plugin is one `.glsl` file. Install it with **PLUGINS → IMPORT FILE**, or copy it to
`Android/data/com.criticalreality.neoncam/files/plugins/` and tap RELOAD.
Tap TEMPLATE to write an example plugin you can edit.

```glsl
// @name Heat Shimmer
// @category Warp
// @desc Wavy hot-air distortion.
// @param uAmount "Amount" 0 1 0.4          <- slider: min max default [step]
// @option uMode "Mode" Soft|Hard 0         <- cycle button: options, default index
// @feedback                                <- optional: enables prev(uv)
// @face                                    <- optional: enables face tracking uniforms
vec4 effect(vec2 uv) {
    float w = sin(uv.y * 60.0 + uTime * 4.0) * 0.004 * uAmount;
    return vec4(src(uv + vec2(w, 0.0)).rgb, 1.0);
}
```

**What plugins can use** (see `app/src/main/assets/shaders/prelude.glsl`):
- Inputs: `src(uv)`, `prev(uv)`, `uTime`, `uResolution`, `px()` (one pixel in uv), `S()` (resolution scale)
- Math helpers: `luma`, `hash`, `noise`, `rgb2hsv`, `hsv2rgb`, `hue`, `bayer2/4/8`, `sobel`, `rot2`, `sdSegment`, `sdTriangle`, `sdStar5`, `glow`
- Face data: `uFace` (presence from 0 to 1), `uEyeL`, `uEyeR`, `uNose`, `uMouth`, `uFaceRect`, and `faceLocal(uv)` / `faceToUv(p)`. In face-local space the origin is between the eyes, 1 unit is the distance between the eyes, and +y points toward the top of the head.

If a shader fails to compile, the app shows the GLSL error log, so you can fix the plugin and import it again.

Scenes are plain JSON (`{"name": "...", "layers": [{"effect": "pixel_roto", "opacity": 1, "blend": 0, "params": {"uPixel": 6}}]}`). You can import them the same way as plugins.

## Settings
Settings covers processing quality (720p, 1080p or 1440p), Fill or Fit display, selfie mirroring and the HUD grid.
It also has two fixes for unusual phones: a rotation fix if the preview shows sideways, and a face-overlay flip fix if stickers move the wrong way on the front camera.
