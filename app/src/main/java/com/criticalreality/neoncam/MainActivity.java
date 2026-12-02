package com.criticalreality.neoncam;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.PointF;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.media.Image;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.OptIn;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.core.ZoomState;
import androidx.camera.core.resolutionselector.AspectRatioStrategy;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import com.google.mlkit.vision.face.FaceLandmark;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;

public class MainActivity extends ComponentActivity implements CameraRenderer.Callback {

    private static final int[] QUALITY = {960, 1440, 1920};
    private static final String[] QUALITY_NAMES = {"SD  720x960", "HD  1080x1440", "FHD 1440x1920"};

    private EffectRegistry registry;
    private LayerStack stack;
    private FaceState face;
    private SceneStore scenes;
    private CameraRenderer renderer;
    private GLSurfaceView glView;
    private HudView hud;
    private SharedPreferences prefs;

    private ProcessCameraProvider provider;
    private Camera camera;
    private boolean useFront = false;
    private boolean cameraGranted = false;
    private ExecutorService analysisExec;
    private FaceDetector detector;

    // settings
    private int qualityIdx = 0;
    private boolean mirrorFront = true;
    private boolean faceFlipFix = false;

    // ui
    private FrameLayout root;
    private FrameLayout sheetHost;
    private String currentSheet = null;
    private LinearLayout sceneStrip;
    private TextView sceneLabel;
    private TextView layersBtn;
    private List<SceneStore.Scene> sceneList = new ArrayList<>();
    private int sceneIndex = -1;
    private long expandedUid = -1;
    private String fxFilter = "";
    private float lastFps = 0;

    private ActivityResultLauncher<String[]> permLauncher;
    private ActivityResultLauncher<String[]> importLauncher;
    private ActivityResultLauncher<String> audioPermLauncher;
    private boolean videoMode = false;
    private TextView shutterView, photoTab, videoTab;
    private GradientDrawable shutterRing;

    private interface ValueSink { void set(float v); }

    // =====================================================================
    // lifecycle
    // =====================================================================
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        hideSystemUi();

        prefs = getSharedPreferences("neoncam", MODE_PRIVATE);
        qualityIdx = Math.max(0, Math.min(2, prefs.getInt("quality", 0)));
        mirrorFront = prefs.getBoolean("mirrorFront", true);
        faceFlipFix = prefs.getBoolean("faceFlipFix", false);
        useFront = prefs.getBoolean("front", false);

        registry = new EffectRegistry(this);
        registry.load();
        stack = new LayerStack(registry);
        face = new FaceState();
        scenes = new SceneStore(this);
        sceneList = scenes.list();

        glView = new GLSurfaceView(this);
        glView.setEGLContextClientVersion(2);
        glView.setEGLConfigChooser(MainActivity::chooseRecordableConfig);
        renderer = new CameraRenderer(glView, registry, stack, face, this);
        glView.setRenderer(renderer);
        glView.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
        renderer.qualityLong = QUALITY[qualityIdx];
        renderer.fit = prefs.getBoolean("fit", false);
        renderer.rotSteps = prefs.getInt("rot", 0) & 3;
        applyMirror();

        buildUi();
        hud.showGrid = prefs.getBoolean("grid", true);

        analysisExec = Executors.newSingleThreadExecutor();
        detector = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setMinFaceSize(0.12f)
                .build());

        // restore last stack, or start with the headline scene
        boolean restored = false;
        String saved = prefs.getString("stack", null);
        if (saved != null) {
            try {
                stack.loadJson(new JSONObject(saved));
                restored = true;
            } catch (Exception ignored) { }
        }
        sceneIndex = prefs.getInt("sceneIdx", -1);
        if (!restored) applyScene(findScene("Pixel Roto"));

        stack.addListener(this::onStackChanged);
        onStackChanged();
        refreshSceneStrip();

        List<String> errs = registry.getLoadErrors();
        if (!errs.isEmpty()) toast("Plugin errors:\n" + errs.get(0));

        permLauncher = registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), res -> {
            Boolean cam = res.get(Manifest.permission.CAMERA);
            cameraGranted = cam != null && cam;
            if (cameraGranted) startCamera();
            else toast("Camera permission is required");
        });
        audioPermLauncher = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            prefs.edit().putBoolean("askedMic", true).apply();
            beginRecording(granted != null && granted);
        });
        importLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri != null) importFile(uri);
        });

        cameraGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
        boolean needStorage = Build.VERSION.SDK_INT < 29 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED;
        if (!cameraGranted || needStorage) {
            List<String> req = new ArrayList<>();
            req.add(Manifest.permission.CAMERA);
            if (needStorage) req.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
            permLauncher.launch(req.toArray(new String[0]));
        } else {
            startCamera();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUi();
        glView.onResume();
    }

    @Override
    protected void onPause() {
        if (renderer.isRecording()) {
            final CountDownLatch latch = new CountDownLatch(1);
            renderer.stopRecording(latch::countDown);
            try {
                latch.await(1500, TimeUnit.MILLISECONDS);
            } catch (InterruptedException ignored) { }
        }
        saveStack();
        if (provider != null) provider.unbindAll();
        camera = null;
        glView.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (detector != null) detector.close();
        if (analysisExec != null) analysisExec.shutdown();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @SuppressWarnings("deprecation")
    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            if (event.getRepeatCount() == 0) shutterPressed();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (currentSheet != null) {
            closeSheet();
            return;
        }
        super.onBackPressed();
    }

    // =====================================================================
    // camera
    // =====================================================================
    private void startCamera() {
        final ListenableFuture<ProcessCameraProvider> f = ProcessCameraProvider.getInstance(this);
        f.addListener(() -> {
            try {
                provider = f.get();
                bindCamera();
            } catch (Exception e) {
                toast("Camera init failed: " + e.getMessage());
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @Override
    public void onSurfaceTextureReady() {
        bindCamera();
    }

    private void bindCamera() {
        if (provider == null || !cameraGranted || renderer.getSurfaceTexture() == null) return;
        provider.unbindAll();
        ResolutionSelector previewSel = new ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .build();
        Preview preview = new Preview.Builder().setResolutionSelector(previewSel).build();
        preview.setSurfaceProvider(ContextCompat.getMainExecutor(this), renderer::provideSurface);

        ResolutionSelector analysisSel = new ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(new ResolutionStrategy(new android.util.Size(640, 480),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build();
        ImageAnalysis analysis = new ImageAnalysis.Builder()
                .setResolutionSelector(analysisSel)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build();
        analysis.setAnalyzer(analysisExec, this::analyze);

        CameraSelector sel = useFront ? CameraSelector.DEFAULT_FRONT_CAMERA : CameraSelector.DEFAULT_BACK_CAMERA;
        try {
            camera = provider.bindToLifecycle(this, sel, preview, analysis);
        } catch (Exception e) {
            try {
                // some devices can't do preview + analysis; fall back to preview only
                camera = provider.bindToLifecycle(this, sel, preview);
                toast("Face tracking unavailable on this camera");
            } catch (Exception e2) {
                toast("Camera bind failed: " + e2.getMessage());
            }
        }
    }

    private void flipCamera() {
        useFront = !useFront;
        prefs.edit().putBoolean("front", useFront).apply();
        applyMirror();
        bindCamera();
    }

    /**
     * The camera framework already mirrors the front camera preview, so the shader flip is only
     * needed when the user wants an un-mirrored selfie.
     */
    private void applyMirror() {
        renderer.mirror = useFront && !mirrorFront;
    }

    private boolean faceMirrored() {
        boolean m = useFront && mirrorFront;
        return m != faceFlipFix;
    }

    // =====================================================================
    // face tracking
    // =====================================================================
    @OptIn(markerClass = ExperimentalGetImage.class)
    private void analyze(ImageProxy proxy) {
        if (!stack.needsFace()) {
            proxy.close();
            return;
        }
        Image img = proxy.getImage();
        if (img == null) {
            proxy.close();
            return;
        }
        final int rot = proxy.getImageInfo().getRotationDegrees();
        final int iw = (rot % 180 == 0) ? proxy.getWidth() : proxy.getHeight();
        final int ih = (rot % 180 == 0) ? proxy.getHeight() : proxy.getWidth();
        InputImage input = InputImage.fromMediaImage(img, rot);
        detector.process(input)
                .addOnSuccessListener(faces -> handleFaces(faces, iw, ih))
                .addOnCompleteListener(t -> proxy.close());
    }

    private void handleFaces(List<Face> faces, int iw, int ih) {
        if (faces == null || faces.isEmpty()) return;
        Face best = null;
        int bestArea = -1;
        for (Face f : faces) {
            Rect b = f.getBoundingBox();
            int a = b.width() * b.height();
            if (a > bestArea) { bestArea = a; best = f; }
        }
        if (best == null) return;
        Rect b = best.getBoundingBox();
        PointF e1 = landmark(best, FaceLandmark.LEFT_EYE, b.left + b.width() * 0.68f, b.top + b.height() * 0.4f);
        PointF e2 = landmark(best, FaceLandmark.RIGHT_EYE, b.left + b.width() * 0.32f, b.top + b.height() * 0.4f);
        PointF nose = landmark(best, FaceLandmark.NOSE_BASE, b.exactCenterX(), b.top + b.height() * 0.62f);
        PointF mouth = landmark(best, FaceLandmark.MOUTH_BOTTOM, b.exactCenterX(), b.top + b.height() * 0.85f);

        float[] out = new float[FaceState.N];
        mapPoint(e1.x, e1.y, iw, ih, out, 0);
        mapPoint(e2.x, e2.y, iw, ih, out, 2);
        mapPoint(nose.x, nose.y, iw, ih, out, 4);
        mapPoint(mouth.x, mouth.y, iw, ih, out, 6);
        float[] c = new float[4];
        mapPoint(b.left, b.top, iw, ih, c, 0);
        mapPoint(b.right, b.bottom, iw, ih, c, 2);
        out[8] = Math.min(c[0], c[2]);
        out[9] = Math.min(c[1], c[3]);
        out[10] = Math.max(c[0], c[2]);
        out[11] = Math.max(c[1], c[3]);
        if (out[0] > out[2]) { // eyeL must be the one on the left of the image
            float tx = out[0], ty = out[1];
            out[0] = out[2]; out[1] = out[3];
            out[2] = tx; out[3] = ty;
        }
        face.setTarget(out);
    }

    private static PointF landmark(Face f, int type, float fx, float fy) {
        FaceLandmark l = f.getLandmark(type);
        return l != null ? l.getPosition() : new PointF(fx, fy);
    }

    /** ML Kit pixel coords (upright, y down) -> processed-image uv (y up). */
    private void mapPoint(float x, float y, int iw, int ih, float[] out, int off) {
        float u = x / iw;
        float v = 1f - y / ih;
        if (faceMirrored()) u = 1f - u;
        double a = -renderer.rotSteps * Math.PI / 2.0;
        float du = u - 0.5f, dv = v - 0.5f;
        float cs = (float) Math.cos(a), sn = (float) Math.sin(a);
        out[off] = cs * du - sn * dv + 0.5f;
        out[off + 1] = sn * du + cs * dv + 0.5f;
    }

    // =====================================================================
    // renderer callbacks
    // =====================================================================
    @Override
    public void onShaderError(String effectName, String log) {
        String msg = log.length() > 400 ? log.substring(0, 400) + "…" : log;
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Shader error: " + effectName)
                .setMessage(msg)
                .setPositiveButton("OK", null)
                .show();
    }

    @Override
    public void onStats(float fps, int procW, int procH) {
        lastFps = fps;
        hud.status = String.format(Locale.US, "NEONCAM // %02d LYR // %2.0f FPS", stack.enabledCount(), fps);
        hud.sub = String.format(Locale.US, "%dx%d  %s  %s", procW, procH, useFront ? "FRONT" : "REAR", stack.needsFace() ? "FACE-TRK ON" : "");
        hud.faceLock = face.presence > 0.5f && stack.needsFace();
    }

    @Override
    public void onCaptured(Bitmap bmp) {
        // background thread
        String name = "NeonCam_" + System.currentTimeMillis() + ".jpg";
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            if (Build.VERSION.SDK_INT >= 29) {
                cv.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/NeonCam");
                cv.put(MediaStore.Images.Media.IS_PENDING, 1);
            }
            Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) throw new IllegalStateException("MediaStore insert failed");
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os == null) throw new IllegalStateException("No output stream");
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, os);
            }
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues done = new ContentValues();
                done.put(MediaStore.Images.Media.IS_PENDING, 0);
                getContentResolver().update(uri, done, null, null);
            }
            runOnUiThread(() -> toast("SAVED  >  Pictures/NeonCam"));
        } catch (Exception e) {
            runOnUiThread(() -> toast("Save failed: " + e.getMessage()));
        } finally {
            bmp.recycle();
        }
    }

    private void capture() {
        hud.flash();
        renderer.requestCapture();
    }

    private void shutterPressed() {
        if (videoMode || renderer.isRecording()) toggleRecording();
        else capture();
    }

    private void toggleRecording() {
        if (renderer.isRecording()) {
            renderer.stopRecording(null);
            return;
        }
        boolean mic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        if (!mic && !prefs.getBoolean("askedMic", false)) {
            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO);
            return;
        }
        beginRecording(mic);
    }

    private void beginRecording(boolean withAudio) {
        if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            toast("Storage permission needed to save videos");
            return;
        }
        VideoRecorder r = new VideoRecorder(this, new VideoRecorder.Listener() {
            @Override public void onRecordingSaved(String where) { runOnUiThread(() -> toast("VIDEO SAVED  >  " + where)); }
            @Override public void onRecordingError(String msg) { runOnUiThread(() -> toast(msg)); }
        });
        renderer.startRecording(r, withAudio);
        if (!withAudio) toast("Recording without sound (mic permission off)");
    }

    @Override
    public void onRecordingStateChanged(boolean recording, String error) {
        hud.recStartMs = recording ? System.currentTimeMillis() : 0;
        updateShutter();
        if (error != null) toast(error);
    }

    private void setVideoMode(boolean v) {
        if (renderer.isRecording()) return;
        videoMode = v;
        updateShutter();
    }

    private void updateShutter() {
        if (shutterView == null) return;
        boolean rec = renderer.isRecording();
        shutterRing.setStroke(dp(4), rec ? Ui.MAGENTA : Ui.CYAN);
        shutterRing.setColor(rec ? 0x66FF2E88 : (videoMode ? 0x33FF2E88 : 0x443DF5FF));
        shutterView.setText(rec ? "■" : "●");
        shutterView.setTextColor(videoMode || rec ? Ui.MAGENTA : Ui.TEXT);
        photoTab.setTextColor(!videoMode ? Ui.CYAN : Ui.DIM);
        videoTab.setTextColor(videoMode ? Ui.MAGENTA : Ui.DIM);
        photoTab.setShadowLayer(!videoMode ? dp(6) : 0, 0, 0, Ui.CYAN);
        videoTab.setShadowLayer(videoMode ? dp(6) : 0, 0, 0, Ui.MAGENTA);
    }

    /** RGB888 + ES2 + EGL_RECORDABLE_ANDROID so the encoder surface can share the context. */
    private static EGLConfig chooseRecordableConfig(EGL10 egl, javax.microedition.khronos.egl.EGLDisplay display) {
        final int EGL_OPENGL_ES2_BIT = 4;
        final int EGL_RECORDABLE_ANDROID = 0x3142;
        int[][] tries = {
                {EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                        EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL_RECORDABLE_ANDROID, 1, EGL10.EGL_NONE},
                {EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                        EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL10.EGL_NONE},
                {EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL10.EGL_NONE}
        };
        for (int[] attribs : tries) {
            EGLConfig[] cfgs = new EGLConfig[1];
            int[] num = new int[1];
            if (egl.eglChooseConfig(display, attribs, cfgs, 1, num) && num[0] > 0 && cfgs[0] != null) return cfgs[0];
        }
        throw new IllegalStateException("No suitable EGL config");
    }

    // =====================================================================
    // stack / scenes
    // =====================================================================
    private void onStackChanged() {
        layersBtn.setText("LAYERS " + stack.size());
        if ("layers".equals(currentSheet)) showLayers();
        saveStack();
    }

    private void saveStack() {
        try {
            prefs.edit().putString("stack", stack.toJson("current").toString()).putInt("sceneIdx", sceneIndex).apply();
        } catch (Exception ignored) { }
    }

    private int findScene(String name) {
        for (int i = 0; i < sceneList.size(); i++) if (sceneList.get(i).name.equalsIgnoreCase(name)) return i;
        return sceneList.isEmpty() ? -1 : 0;
    }

    private void applyScene(int idx) {
        if (idx < 0 || idx >= sceneList.size()) return;
        sceneIndex = idx;
        stack.loadJson(sceneList.get(idx).json);
        expandedUid = -1;
        if (sceneLabel != null) {
            sceneLabel.setText(sceneList.get(idx).name.toUpperCase(Locale.US));
            sceneLabel.setAlpha(1f);
            sceneLabel.animate().cancel();
            sceneLabel.animate().alpha(0.35f).setStartDelay(1200).setDuration(600).start();
        }
        refreshSceneStrip();
    }

    private void cycleScene(int dir) {
        if (sceneList.isEmpty()) return;
        int n = sceneList.size();
        int i = sceneIndex < 0 ? 0 : ((sceneIndex + dir) % n + n) % n;
        applyScene(i);
    }

    // =====================================================================
    // UI construction
    // =====================================================================
    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        root.addView(glView, new FrameLayout.LayoutParams(-1, -1));
        hud = new HudView(this);
        root.addView(hud, new FrameLayout.LayoutParams(-1, -1));

        // gestures on the preview
        final GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }

            @Override public boolean onDoubleTap(MotionEvent e) { flipCamera(); return true; }

            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                if (currentSheet != null) closeSheet();
                return true;
            }

            @Override public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (Math.abs(vx) > Math.abs(vy) * 1.3f && Math.abs(vx) > 600) {
                    cycleScene(vx < 0 ? 1 : -1);
                    return true;
                }
                return false;
            }
        });
        final ScaleGestureDetector sgd = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                if (camera == null) return true;
                ZoomState zs = camera.getCameraInfo().getZoomState().getValue();
                if (zs == null) return true;
                float z = zs.getZoomRatio() * d.getScaleFactor();
                z = Math.max(zs.getMinZoomRatio(), Math.min(zs.getMaxZoomRatio(), z));
                camera.getCameraControl().setZoomRatio(z);
                return true;
            }
        });
        glView.setOnTouchListener((v, e) -> {
            sgd.onTouchEvent(e);
            if (!sgd.isInProgress()) gd.onTouchEvent(e);
            return true;
        });

        // ---- top bar ----
        LinearLayout top = Ui.row(this);
        top.setPadding(dp(10), dp(12), dp(10), 0);
        top.addView(Ui.button(this, "⟲ FLIP", Ui.CYAN, v -> flipCamera()), Ui.margins(this, -2, -2, 0, 0, 6, 0));
        top.addView(Ui.button(this, "SCENES", Ui.CYAN, v -> toggleSheet("scenes")), Ui.margins(this, -2, -2, 0, 0, 6, 0));
        top.addView(Ui.button(this, "PLUGINS", Ui.VIOLET, v -> toggleSheet("plugins")), Ui.margins(this, -2, -2, 0, 0, 6, 0));
        View spacer = new View(this);
        top.addView(spacer, Ui.lp(0, 1, 1f));
        top.addView(Ui.button(this, "⚙", Ui.CYAN, v -> toggleSheet("settings")), Ui.lp(-2, -2, 0));
        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        root.addView(top, topLp);

        // ---- bottom controls ----
        LinearLayout bottom = Ui.col(this);
        bottom.setGravity(Gravity.CENTER_HORIZONTAL);
        bottom.setPadding(0, 0, 0, dp(18));

        sceneLabel = Ui.text(this, "", 20, Ui.MAGENTA, true);
        sceneLabel.setLetterSpacing(0.3f);
        sceneLabel.setShadowLayer(dp(8), 0, 0, Ui.MAGENTA);
        sceneLabel.setGravity(Gravity.CENTER);
        bottom.addView(sceneLabel, Ui.margins(this, -2, -2, 0, 0, 0, 6));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        sceneStrip = Ui.row(this);
        sceneStrip.setPadding(dp(10), 0, dp(10), 0);
        hs.addView(sceneStrip);
        bottom.addView(hs, Ui.margins(this, -1, -2, 0, 0, 0, 12));

        LinearLayout ctl = Ui.row(this);
        ctl.setGravity(Gravity.CENTER);
        layersBtn = Ui.button(this, "LAYERS 0", Ui.CYAN, v -> toggleSheet("layers"));
        ctl.addView(layersBtn, Ui.lp(dp(118), -2, 0));

        LinearLayout modes = Ui.row(this);
        modes.setGravity(Gravity.CENTER);
        photoTab = Ui.text(this, "PHOTO", 12, Ui.CYAN, true);
        photoTab.setPadding(dp(14), dp(4), dp(14), dp(4));
        photoTab.setOnClickListener(v -> setVideoMode(false));
        videoTab = Ui.text(this, "VIDEO", 12, Ui.DIM, true);
        videoTab.setPadding(dp(14), dp(4), dp(14), dp(4));
        videoTab.setOnClickListener(v -> setVideoMode(true));
        modes.addView(photoTab);
        modes.addView(Ui.text(this, "|", 12, Ui.DIM, false));
        modes.addView(videoTab);
        bottom.addView(modes, Ui.margins(this, -2, -2, 0, 0, 0, 8));

        TextView shutter = new TextView(this);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(0x44FF2E88);
        ring.setStroke(dp(4), Ui.CYAN);
        shutter.setBackground(ring);
        shutter.setText("●");
        shutter.setTextColor(Ui.MAGENTA);
        shutter.setTextSize(30);
        shutter.setGravity(Gravity.CENTER);
        shutter.setShadowLayer(dp(10), 0, 0, Ui.MAGENTA);
        shutter.setOnClickListener(v -> {
            v.animate().scaleX(0.85f).scaleY(0.85f).setDuration(80).withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()).start();
            shutterPressed();
        });
        shutter.setOnLongClickListener(v -> {
            // long-press = quick video, whatever mode you're in
            if (!renderer.isRecording()) toggleRecording();
            return true;
        });
        shutterView = shutter;
        shutterRing = ring;
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(dp(78), dp(78));
        sLp.setMargins(dp(22), 0, dp(22), 0);
        ctl.addView(shutter, sLp);

        ctl.addView(Ui.button(this, "FX  +", Ui.MAGENTA, v -> toggleSheet("fx")), Ui.lp(dp(118), -2, 0));
        bottom.addView(ctl);

        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        // ---- sheet host ----
        sheetHost = new FrameLayout(this);
        sheetHost.setVisibility(View.GONE);
        int sheetH = (int) (getResources().getDisplayMetrics().heightPixels * 0.62f);
        FrameLayout.LayoutParams shLp = new FrameLayout.LayoutParams(-1, sheetH, Gravity.BOTTOM);
        shLp.setMargins(dp(6), 0, dp(6), dp(6));
        root.addView(sheetHost, shLp);

        setContentView(root);
        updateShutter();
    }

    private int dp(float v) { return Ui.dp(this, v); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void refreshSceneStrip() {
        if (sceneStrip == null) return;
        sceneStrip.removeAllViews();
        for (int i = 0; i < sceneList.size(); i++) {
            final int idx = i;
            boolean sel = i == sceneIndex;
            TextView chip = Ui.text(this, sceneList.get(i).name.toUpperCase(Locale.US), 11, sel ? 0xFF07060F : Ui.TEXT, true);
            chip.setPadding(dp(12), dp(7), dp(12), dp(7));
            chip.setBackground(Ui.chamfer(this, sel ? Ui.MAGENTA : 0x993DF5FF, sel ? Ui.MAGENTA : 0x88070612));
            chip.setOnClickListener(v -> applyScene(idx));
            sceneStrip.addView(chip, Ui.margins(this, -2, -2, 0, 0, 6, 0));
        }
    }

    // ---- sheets ----
    private void toggleSheet(String which) {
        if (which.equals(currentSheet)) { closeSheet(); return; }
        switch (which) {
            case "layers": showLayers(); break;
            case "fx": showFx(); break;
            case "scenes": showScenes(); break;
            case "settings": showSettings(); break;
            case "plugins": showPlugins(); break;
            default: break;
        }
    }

    private void closeSheet() {
        currentSheet = null;
        sheetHost.animate().translationY(sheetHost.getHeight()).setDuration(160).withEndAction(() -> {
            sheetHost.setVisibility(View.GONE);
            sheetHost.removeAllViews();
            sheetHost.setTranslationY(0);
        }).start();
    }

    /** Shows a panel. If keepScroll, the scroll position of the same sheet is preserved. */
    private void showSheet(String key, String title, View content, View... headerButtons) {
        int scrollY = 0;
        if (key.equals(currentSheet) && sheetHost.getChildCount() > 0) {
            View old = sheetHost.findViewWithTag("scroll");
            if (old != null) scrollY = old.getScrollY();
        }
        boolean wasHidden = sheetHost.getVisibility() != View.VISIBLE;
        currentSheet = key;
        sheetHost.removeAllViews();

        LinearLayout panel = Ui.col(this);
        panel.setBackground(Ui.frame(this, Ui.CYAN, Ui.PANEL, 14));
        panel.setPadding(dp(12), dp(10), dp(12), dp(10));
        panel.setClickable(true); // swallow touches

        LinearLayout head = Ui.row(this);
        TextView t = Ui.text(this, title, 13, Ui.CYAN, true);
        t.setShadowLayer(dp(6), 0, 0, Ui.CYAN);
        head.addView(t, Ui.lp(0, -2, 1f));
        for (View b : headerButtons) head.addView(b, Ui.margins(this, -2, -2, 4, 0, 0, 0));
        head.addView(Ui.iconButton(this, "✕", Ui.MAGENTA, v -> closeSheet()), Ui.margins(this, -2, -2, 6, 0, 0, 0));
        panel.addView(head);

        View div = new View(this);
        div.setBackgroundColor(0x553DF5FF);
        panel.addView(div, Ui.margins(this, -1, 2, 0, 8, 0, 6));

        ScrollView sv = new ScrollView(this);
        sv.setTag("scroll");
        sv.addView(content);
        panel.addView(sv, Ui.lp(-1, 0, 1f));
        sheetHost.addView(panel, new FrameLayout.LayoutParams(-1, -1));
        sheetHost.setVisibility(View.VISIBLE);
        final int sy = scrollY;
        sv.post(() -> sv.scrollTo(0, sy));
        if (wasHidden) {
            sheetHost.setTranslationY(sheetHost.getLayoutParams().height);
            sheetHost.animate().translationY(0).setDuration(200).start();
        }
    }

    // ---- LAYERS ----
    private void showLayers() {
        LinearLayout list = Ui.col(this);
        List<Layer> ls = stack.snapshot();
        if (ls.isEmpty()) {
            TextView hint = Ui.text(this, "Stack is empty.\nTap  FX +  to add an effect, or pick a scene.", 12, Ui.DIM, false);
            hint.setPadding(dp(4), dp(16), dp(4), dp(16));
            list.addView(hint);
        }
        TextView order = Ui.text(this, "TOP ▲ applied last", 10, Ui.DIM, false);
        if (!ls.isEmpty()) list.addView(order, Ui.margins(this, -2, -2, 2, 0, 0, 4));
        for (int i = ls.size() - 1; i >= 0; i--) list.addView(layerCard(ls.get(i), i));
        if (!ls.isEmpty()) {
            TextView cam = Ui.text(this, "▼ CAMERA INPUT", 10, Ui.DIM, false);
            list.addView(cam, Ui.margins(this, -2, -2, 2, 4, 0, 0));
        }
        showSheet("layers", "LAYER STACK // " + ls.size(), list,
                Ui.button(this, "+ FX", Ui.MAGENTA, v -> showFx()),
                Ui.button(this, "SAVE", Ui.CYAN, v -> promptSaveScene()),
                Ui.button(this, "CLR", Ui.AMBER, v -> { stack.clear(); sceneIndex = -1; refreshSceneStrip(); }));
    }

    private View layerCard(final Layer l, int index) {
        final EffectDef d = registry.get(l.effectId);
        boolean expanded = l.uid == expandedUid;
        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.frame(this, expanded ? Ui.MAGENTA : 0x663DF5FF, Ui.CARD, 8));
        card.setPadding(dp(8), dp(6), dp(8), dp(6));

        LinearLayout head = Ui.row(this);
        head.addView(Ui.iconButton(this, l.enabled ? "◉" : "○", l.enabled ? Ui.CYAN : Ui.DIM, v -> {
            l.enabled = !l.enabled;
            stack.notifyChanged();
        }));
        LinearLayout names = Ui.col(this);
        names.setPadding(dp(8), 0, dp(4), 0);
        String nm = d == null ? l.effectId : d.name;
        TextView title = Ui.text(this, String.format(Locale.US, "%02d  %s", index + 1, nm.toUpperCase(Locale.US)), 13, l.enabled ? Ui.TEXT : Ui.DIM, true);
        String meta = (d == null ? "" : d.category) + "  ·  " + Layer.BLEND_NAMES[l.blend] + "  ·  " + Math.round(l.opacity * 100) + "%"
                + (d != null && d.face ? "  ·  FACE" : "") + (d != null && !d.builtin ? "  ·  PLUGIN" : "");
        names.addView(title);
        names.addView(Ui.text(this, meta, 10, Ui.DIM, false));
        names.setClickable(true);
        names.setOnClickListener(v -> {
            expandedUid = (l.uid == expandedUid) ? -1 : l.uid;
            showLayers();
        });
        head.addView(names, Ui.lp(0, -2, 1f));
        head.addView(Ui.iconButton(this, "▲", Ui.CYAN, v -> stack.move(l, 1)), Ui.margins(this, -2, -2, 2, 0, 0, 0));
        head.addView(Ui.iconButton(this, "▼", Ui.CYAN, v -> stack.move(l, -1)), Ui.margins(this, -2, -2, 2, 0, 0, 0));
        head.addView(Ui.iconButton(this, "✕", Ui.MAGENTA, v -> stack.remove(l)), Ui.margins(this, -2, -2, 2, 0, 0, 0));
        card.addView(head);

        if (expanded && d != null) {
            if (!d.desc.isEmpty()) {
                TextView desc = Ui.text(this, d.desc, 11, Ui.DIM, false);
                card.addView(desc, Ui.margins(this, -1, -2, 2, 6, 2, 2));
            }
            LinearLayout tools = Ui.row(this);
            tools.addView(Ui.button(this, "BLEND: " + Layer.BLEND_NAMES[l.blend].toUpperCase(Locale.US), Ui.VIOLET, v -> {
                l.blend = (l.blend + 1) % Layer.BLEND_NAMES.length;
                stack.notifyChanged();
            }), Ui.lp(0, -2, 1f));
            tools.addView(Ui.button(this, "DUP", Ui.CYAN, v -> stack.duplicate(l)), Ui.margins(this, -2, -2, 6, 0, 0, 0));
            tools.addView(Ui.button(this, "RESET", Ui.AMBER, v -> {
                l.values.clear();
                l.opacity = 1f;
                l.blend = 0;
                stack.notifyChanged();
            }), Ui.margins(this, -2, -2, 6, 0, 0, 0));
            card.addView(tools, Ui.margins(this, -1, -2, 0, 6, 0, 2));

            card.addView(sliderRow("Opacity", 0f, 1f, 0f, l.opacity, Ui.MAGENTA, v -> l.opacity = v));
            for (final EffectDef.Param p : d.params) {
                if (p.isOption()) {
                    int cur = Math.round(l.get(p));
                    cur = Math.max(0, Math.min(p.options.length - 1, cur));
                    final TextView ob = Ui.button(this, p.label.toUpperCase(Locale.US) + ":  " + p.options[cur], Ui.CYAN, null);
                    ob.setOnClickListener(v -> {
                        int n = (Math.round(l.get(p)) + 1) % p.options.length;
                        l.set(p, n);
                        ob.setText(p.label.toUpperCase(Locale.US) + ":  " + p.options[n]);
                    });
                    card.addView(ob, Ui.margins(this, -1, -2, 0, 6, 0, 0));
                } else {
                    card.addView(sliderRow(p.label, p.min, p.max, p.step, l.get(p), Ui.CYAN, v -> l.set(p, v)));
                }
            }
        }
        LinearLayout.LayoutParams lp = Ui.margins(this, -1, -2, 0, 0, 0, 6);
        card.setLayoutParams(lp);
        return card;
    }

    private View sliderRow(String label, final float min, final float max, final float step, float value, int color, final ValueSink sink) {
        LinearLayout box = Ui.col(this);
        box.setPadding(0, dp(6), 0, 0);
        LinearLayout r = Ui.row(this);
        r.addView(Ui.text(this, label.toUpperCase(Locale.US), 10, Ui.DIM, true), Ui.lp(0, -2, 1f));
        final TextView val = Ui.text(this, Ui.fmt(value), 10, color, true);
        r.addView(val);
        box.addView(r);
        SeekBar s = Ui.slider(this, color);
        float range = Math.max(max - min, 1e-6f);
        s.setProgress(Math.round((value - min) / range * 1000f));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                float v = min + (max - min) * progress / 1000f;
                if (step > 0) v = min + Math.round((v - min) / step) * step;
                sink.set(v);
                val.setText(Ui.fmt(v));
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { saveStack(); }
        });
        box.addView(s, Ui.lp(-1, -2, 0));
        return box;
    }

    // ---- FX BROWSER ----
    private void showFx() {
        LinearLayout content = Ui.col(this);
        EditText search = new EditText(this);
        search.setHint("search effects…");
        search.setHintTextColor(Ui.DIM);
        search.setTextColor(Ui.TEXT);
        search.setTypeface(Ui.MONO);
        search.setTextSize(13);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setBackground(Ui.frame(this, 0x993DF5FF, 0x66000000, 6));
        search.setPadding(dp(10), dp(8), dp(10), dp(8));
        search.setText(fxFilter);
        content.addView(search, Ui.margins(this, -1, -2, 0, 0, 0, 8));
        final LinearLayout list = Ui.col(this);
        content.addView(list);
        fillFxList(list);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                fxFilter = e.toString().trim().toLowerCase(Locale.US);
                fillFxList(list);
            }
        });
        showSheet("fx", "ADD EFFECT // " + registry.all().size(), content);
    }

    private void fillFxList(LinearLayout list) {
        list.removeAllViews();
        List<EffectDef> all = registry.all();
        for (String cat : registry.categories()) {
            List<EffectDef> items = new ArrayList<>();
            for (EffectDef d : all) {
                if (!d.category.equals(cat)) continue;
                if (!fxFilter.isEmpty() && !(d.name.toLowerCase(Locale.US).contains(fxFilter)
                        || d.desc.toLowerCase(Locale.US).contains(fxFilter) || cat.toLowerCase(Locale.US).contains(fxFilter))) continue;
                items.add(d);
            }
            if (items.isEmpty()) continue;
            TextView h = Ui.text(this, "// " + cat.toUpperCase(Locale.US), 11, Ui.MAGENTA, true);
            list.addView(h, Ui.margins(this, -2, -2, 2, 10, 0, 4));
            LinearLayout rowL = null;
            for (int i = 0; i < items.size(); i++) {
                if (i % 2 == 0) {
                    rowL = Ui.row(this);
                    rowL.setGravity(Gravity.TOP);
                    list.addView(rowL, Ui.margins(this, -1, -2, 0, 0, 0, 6));
                }
                final EffectDef d = items.get(i);
                LinearLayout c = Ui.col(this);
                c.setBackground(Ui.chamfer(this, d.face ? 0xAAFF2E88 : 0x883DF5FF, Ui.CARD));
                c.setPadding(dp(10), dp(8), dp(10), dp(8));
                String badge = (d.face ? " ◉" : "") + (d.feedback ? " ∞" : "") + (!d.builtin ? " ⬢" : "");
                c.addView(Ui.text(this, d.name.toUpperCase(Locale.US) + badge, 12, Ui.TEXT, true));
                TextView desc = Ui.text(this, d.desc, 10, Ui.DIM, false);
                desc.setMaxLines(3);
                c.addView(desc);
                c.setClickable(true);
                c.setOnClickListener(v -> {
                    Layer l = stack.add(d.id);
                    expandedUid = l.uid;
                    sceneIndex = -1;
                    refreshSceneStrip();
                    showLayers();
                    if (d.face) toast("Face filter: point the camera at a face");
                });
                LinearLayout.LayoutParams lp = Ui.lp(0, -2, 1f);
                lp.setMargins(i % 2 == 0 ? 0 : dp(3), 0, i % 2 == 0 ? dp(3) : 0, 0);
                rowL.addView(c, lp);
            }
            if (items.size() % 2 == 1 && rowL != null) rowL.addView(new View(this), Ui.lp(0, 1, 1f));
        }
        TextView legend = Ui.text(this, "◉ face tracked   ∞ uses previous frame   ⬢ plugin", 10, Ui.DIM, false);
        list.addView(legend, Ui.margins(this, -2, -2, 2, 10, 0, 4));
    }

    // ---- SCENES ----
    private void showScenes() {
        sceneList = scenes.list();
        LinearLayout list = Ui.col(this);
        TextView tip = Ui.text(this, "Tip: swipe left/right on the camera to cycle scenes. Double-tap flips the camera, pinch zooms.", 10, Ui.DIM, false);
        list.addView(tip, Ui.margins(this, -1, -2, 2, 0, 2, 8));
        for (int i = 0; i < sceneList.size(); i++) {
            final int idx = i;
            final SceneStore.Scene s = sceneList.get(i);
            LinearLayout r = Ui.row(this);
            r.setBackground(Ui.chamfer(this, i == sceneIndex ? Ui.MAGENTA : 0x663DF5FF, Ui.CARD));
            r.setPadding(dp(10), dp(8), dp(8), dp(8));
            LinearLayout names = Ui.col(this);
            names.addView(Ui.text(this, s.name.toUpperCase(Locale.US), 13, Ui.TEXT, true));
            int n = s.json.optJSONArray("layers") == null ? 0 : s.json.optJSONArray("layers").length();
            names.addView(Ui.text(this, n + " layers" + (s.builtin ? "" : "  ·  saved"), 10, Ui.DIM, false));
            r.addView(names, Ui.lp(0, -2, 1f));
            if (!s.builtin) {
                r.addView(Ui.iconButton(this, "✕", Ui.MAGENTA, v -> {
                    scenes.delete(s);
                    sceneList = scenes.list();
                    if (sceneIndex >= sceneList.size()) sceneIndex = -1;
                    refreshSceneStrip();
                    showScenes();
                }));
            }
            r.setClickable(true);
            r.setOnClickListener(v -> { applyScene(idx); showScenes(); });
            list.addView(r, Ui.margins(this, -1, -2, 0, 0, 0, 6));
        }
        showSheet("scenes", "SCENES // " + sceneList.size(), list,
                Ui.button(this, "SAVE CURRENT", Ui.CYAN, v -> promptSaveScene()));
    }

    private void promptSaveScene() {
        final EditText name = new EditText(this);
        name.setHint("Scene name");
        name.setSingleLine(true);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Save scene")
                .setView(name)
                .setPositiveButton("Save", (dlg, w) -> {
                    String n = name.getText().toString().trim();
                    if (n.isEmpty()) n = "My Scene";
                    try {
                        scenes.save(n, stack.toJson(n));
                        sceneList = scenes.list();
                        sceneIndex = findScene(n);
                        refreshSceneStrip();
                        toast("Scene saved");
                        if ("scenes".equals(currentSheet)) showScenes();
                    } catch (Exception e) {
                        toast("Save failed: " + e.getMessage());
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---- SETTINGS ----
    private void showSettings() {
        LinearLayout list = Ui.col(this);
        list.addView(settingButton("QUALITY:  " + QUALITY_NAMES[qualityIdx], v -> {
            qualityIdx = (qualityIdx + 1) % QUALITY.length;
            renderer.qualityLong = QUALITY[qualityIdx];
            prefs.edit().putInt("quality", qualityIdx).apply();
            showSettings();
        }));
        list.addView(settingButton("DISPLAY:  " + (renderer.fit ? "FIT (whole photo)" : "FILL (crop to screen)"), v -> {
            renderer.fit = !renderer.fit;
            prefs.edit().putBoolean("fit", renderer.fit).apply();
            showSettings();
        }));
        list.addView(settingButton("MIRROR SELFIE:  " + (mirrorFront ? "ON" : "OFF"), v -> {
            mirrorFront = !mirrorFront;
            prefs.edit().putBoolean("mirrorFront", mirrorFront).apply();
            applyMirror();
            showSettings();
        }));
        list.addView(settingButton("ROTATION FIX:  " + (renderer.rotSteps * 90) + "°", v -> {
            renderer.rotSteps = (renderer.rotSteps + 1) & 3;
            prefs.edit().putInt("rot", renderer.rotSteps).apply();
            showSettings();
        }));
        list.addView(settingButton("FACE OVERLAY FLIP FIX:  " + (faceFlipFix ? "ON" : "OFF"), v -> {
            faceFlipFix = !faceFlipFix;
            prefs.edit().putBoolean("faceFlipFix", faceFlipFix).apply();
            showSettings();
        }));
        list.addView(settingButton("HUD GRID:  " + (hud.showGrid ? "ON" : "OFF"), v -> {
            hud.showGrid = !hud.showGrid;
            prefs.edit().putBoolean("grid", hud.showGrid).apply();
            showSettings();
        }));
        TextView info = Ui.text(this,
                "Photos save to Pictures/NeonCam at the processing quality.\n" +
                "Volume keys = shutter.\n" +
                "If the preview is sideways on your phone, use ROTATION FIX. " +
                "If face stickers move the wrong way on the front camera, toggle FACE OVERLAY FLIP FIX.\n\n" +
                String.format(Locale.US, "Last FPS: %.0f", lastFps), 11, Ui.DIM, false);
        list.addView(info, Ui.margins(this, -1, -2, 2, 10, 2, 0));
        showSheet("settings", "SYSTEM CONFIG", list);
    }

    private View settingButton(String label, View.OnClickListener l) {
        TextView b = Ui.button(this, label, Ui.CYAN, l);
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        b.setLayoutParams(Ui.margins(this, -1, -2, 0, 0, 0, 6));
        return b;
    }

    // ---- PLUGINS ----
    private void showPlugins() {
        LinearLayout list = Ui.col(this);
        TextView about = Ui.text(this,
                "Effects are single .glsl files with a // @ header. Import one from your phone, or copy files into:\n" +
                registry.pluginDir().getAbsolutePath() +
                "\nthen tap RELOAD. Scenes (.json) can be imported the same way.", 11, Ui.DIM, false);
        list.addView(about, Ui.margins(this, -1, -2, 2, 0, 2, 8));

        LinearLayout btns = Ui.row(this);
        btns.addView(Ui.button(this, "IMPORT FILE", Ui.MAGENTA, v -> importLauncher.launch(new String[]{"*/*"})), Ui.lp(0, -2, 1f));
        btns.addView(Ui.button(this, "RELOAD", Ui.CYAN, v -> reloadPlugins()), Ui.margins(this, -2, -2, 6, 0, 0, 0));
        btns.addView(Ui.button(this, "TEMPLATE", Ui.VIOLET, v -> writeTemplate()), Ui.margins(this, -2, -2, 6, 0, 0, 0));
        list.addView(btns, Ui.margins(this, -1, -2, 0, 0, 0, 8));

        int count = 0;
        for (final EffectDef d : registry.all()) {
            if (d.builtin) continue;
            count++;
            LinearLayout r = Ui.row(this);
            r.setBackground(Ui.chamfer(this, 0x889A5BFF, Ui.CARD));
            r.setPadding(dp(10), dp(8), dp(8), dp(8));
            LinearLayout n = Ui.col(this);
            n.addView(Ui.text(this, d.name.toUpperCase(Locale.US), 12, Ui.TEXT, true));
            n.addView(Ui.text(this, d.id + ".glsl  ·  " + d.category + "  ·  " + d.params.size() + " params", 10, Ui.DIM, false));
            r.addView(n, Ui.lp(0, -2, 1f));
            r.addView(Ui.button(this, "ADD", Ui.CYAN, v -> {
                Layer l = stack.add(d.id);
                expandedUid = l.uid;
                showLayers();
            }));
            r.addView(Ui.iconButton(this, "✕", Ui.MAGENTA, v -> {
                File f = new File(registry.pluginDir(), d.id + ".glsl");
                if (f.delete()) toast("Deleted " + f.getName());
                reloadPlugins();
            }), Ui.margins(this, -2, -2, 6, 0, 0, 0));
            list.addView(r, Ui.margins(this, -1, -2, 0, 0, 0, 6));
        }
        if (count == 0) list.addView(Ui.text(this, "No plugins installed yet. Tap TEMPLATE to create an example.", 11, Ui.DIM, false));
        for (String err : registry.getLoadErrors()) {
            list.addView(Ui.text(this, "⚠ " + err, 10, Ui.AMBER, false), Ui.margins(this, -1, -2, 0, 6, 0, 0));
        }
        showSheet("plugins", "PLUGINS // " + count, list);
    }

    private void reloadPlugins() {
        registry.load();
        renderer.invalidatePrograms();
        stack.notifyChanged();
        if ("plugins".equals(currentSheet)) showPlugins();
        toast("Reloaded " + registry.all().size() + " effects");
    }

    private void writeTemplate() {
        File f = new File(registry.pluginDir(), "my_plugin.glsl");
        try (FileOutputStream os = new FileOutputStream(f)) {
            os.write(PLUGIN_TEMPLATE.getBytes(StandardCharsets.UTF_8));
            toast("Wrote " + f.getName());
        } catch (Exception e) {
            toast("Failed: " + e.getMessage());
        }
        reloadPlugins();
    }

    private void importFile(Uri uri) {
        try {
            String text;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IllegalStateException("Cannot open file");
                text = EffectRegistry.readAll(in);
            }
            String trimmed = text.trim();
            if (trimmed.startsWith("{")) {
                JSONObject o = new JSONObject(trimmed);
                String n = o.optString("name", "Imported");
                scenes.save(n, o);
                sceneList = scenes.list();
                applyScene(findScene(n));
                toast("Scene imported: " + n);
                return;
            }
            String base = uri.getLastPathSegment() == null ? "plugin" : uri.getLastPathSegment();
            int slash = base.lastIndexOf('/');
            if (slash >= 0) base = base.substring(slash + 1);
            int colon = base.lastIndexOf(':');
            if (colon >= 0) base = base.substring(colon + 1);
            if (base.endsWith(".glsl")) base = base.substring(0, base.length() - 5);
            base = base.toLowerCase(Locale.US).replaceAll("[^a-z0-9_]+", "_");
            if (base.isEmpty() || !Character.isLetter(base.charAt(0))) base = "plugin_" + base;
            EffectDef d = EffectDef.parse(base, text, false); // validates the header
            File out = new File(registry.pluginDir(), d.id + ".glsl");
            try (FileOutputStream os = new FileOutputStream(out)) {
                os.write(text.getBytes(StandardCharsets.UTF_8));
            }
            registry.load();
            renderer.invalidatePrograms();
            Layer l = stack.add(d.id);
            expandedUid = l.uid;
            showLayers();
            toast("Plugin installed: " + d.name);
        } catch (Exception e) {
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Import failed")
                    .setMessage(String.valueOf(e.getMessage()))
                    .setPositiveButton("OK", null)
                    .show();
        }
    }

    private static final String PLUGIN_TEMPLATE =
            "// @name My Plugin\n" +
            "// @category Plugins\n" +
            "// @desc Example plugin: neon tint with animated stripes. Edit me!\n" +
            "// @param uHue \"Hue\" 0 1 0.8\n" +
            "// @param uStripes \"Stripes\" 0 1 0.5\n" +
            "// @option uMode \"Mode\" Tint|Stripes|Both 2\n" +
            "//\n" +
            "// Available: src(uv), prev(uv) (needs @feedback), uTime, uResolution, px(), S(),\n" +
            "// luma(), hash(), noise(), rgb2hsv(), hsv2rgb(), hue(), bayer4(), sobel(), rot2(),\n" +
            "// face helpers (needs @face): uFace, faceLocal(uv), faceToUv(), uEyeL/R, uNose, uMouth.\n" +
            "// Return vec4(color, alpha). Alpha works as a mask for the layer's blend/opacity.\n" +
            "vec4 effect(vec2 uv) {\n" +
            "    vec3 c = src(uv).rgb;\n" +
            "    vec3 tint = hue(uHue) * luma(c) * 1.4;\n" +
            "    float s = step(0.5, fract(uv.y * 40.0 - uTime));\n" +
            "    vec3 striped = mix(c, c * 0.4, s * uStripes);\n" +
            "    if (uMode < 0.5) return vec4(tint, 1.0);\n" +
            "    if (uMode < 1.5) return vec4(striped, 1.0);\n" +
            "    return vec4(mix(striped, tint, 0.6), 1.0);\n" +
            "}\n";
}
