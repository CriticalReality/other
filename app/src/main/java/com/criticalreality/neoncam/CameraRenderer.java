package com.criticalreality.neoncam;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLExt;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.os.Handler;
import android.os.Looper;
import android.util.Size;
import android.view.Surface;

import androidx.camera.core.SurfaceRequest;
import androidx.core.content.ContextCompat;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * GL pipeline:
 *   camera (OES) -> pass0 (orient/mirror) -> layer 1 -> layer 2 -> ... -> screen (fill/fit)
 * Layers ping-pong between two FBOs. Feedback effects get their own history FBO.
 */
public class CameraRenderer implements GLSurfaceView.Renderer, SurfaceTexture.OnFrameAvailableListener {

    public interface Callback {
        void onSurfaceTextureReady();
        void onShaderError(String effectName, String log);
        void onStats(float fps, int procW, int procH);
        void onCaptured(Bitmap bmp);
        void onRecordingStateChanged(boolean recording, String error);
    }

    private static final String VS =
            "attribute vec2 aPos;\n" +
            "varying vec2 vUv;\n" +
            "void main() { vUv = aPos * 0.5 + 0.5; gl_Position = vec4(aPos, 0.0, 1.0); }\n";

    private static final String OES_FS =
            "#extension GL_OES_EGL_image_external : require\n" +
            "precision highp float;\n" +
            "varying vec2 vUv;\n" +
            "uniform samplerExternalOES uTex;\n" +
            "uniform mat4 uTexMatrix;\n" +
            "uniform float uMirror;\n" +
            "uniform float uRot;\n" +
            "void main() {\n" +
            "  vec2 uv = vUv - 0.5;\n" +
            "  float s = sin(uRot); float c = cos(uRot);\n" +
            "  uv = vec2(c * uv.x - s * uv.y, s * uv.x + c * uv.y) + 0.5;\n" +
            "  if (uMirror > 0.5) uv.x = 1.0 - uv.x;\n" +
            "  vec2 tc = (uTexMatrix * vec4(uv, 0.0, 1.0)).xy;\n" +
            "  gl_FragColor = vec4(texture2D(uTex, tc).rgb, 1.0);\n" +
            "}\n";

    private static final String BLIT_FS =
            "precision mediump float;\n" +
            "varying vec2 vUv;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec2 uScale;\n" +
            "void main() {\n" +
            "  vec2 uv = (vUv - 0.5) * uScale + 0.5;\n" +
            "  if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) { gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0); return; }\n" +
            "  gl_FragColor = vec4(texture2D(uTex, uv).rgb, 1.0);\n" +
            "}\n";

    private static class Fbo {
        int tex, fbo, w, h;

        Fbo(int w, int h) {
            this.w = w;
            this.h = h;
            int[] t = new int[1];
            GLES20.glGenTextures(1, t, 0);
            tex = t[0];
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            int[] f = new int[1];
            GLES20.glGenFramebuffers(1, f, 0);
            fbo = f[0];
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo);
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, tex, 0);
            GLES20.glClearColor(0f, 0f, 0f, 1f);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        }

        void release() {
            GLES20.glDeleteFramebuffers(1, new int[]{fbo}, 0);
            GLES20.glDeleteTextures(1, new int[]{tex}, 0);
        }
    }

    private static class Prog {
        final int id;
        final Map<String, Integer> locs = new HashMap<>();

        Prog(int id) { this.id = id; }

        int loc(String name) {
            Integer l = locs.get(name);
            if (l == null) {
                l = GLES20.glGetUniformLocation(id, name);
                locs.put(name, l);
            }
            return l;
        }
    }

    private final GLSurfaceView view;
    private final EffectRegistry registry;
    private final LayerStack stack;
    private final FaceState face;
    private final Callback cb;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Executor mainExec;

    private volatile SurfaceTexture surfaceTexture;
    private int oesTex;
    private Prog oesProg, blitProg;
    private FloatBuffer quad;
    private final float[] texMatrix = new float[16];

    private Fbo fboA, fboB;
    private final Map<Long, Fbo> history = new HashMap<>();
    private final Map<String, Prog> programs = new HashMap<>();
    private final Set<String> failed = new HashSet<>();
    private volatile boolean invalidate = false;

    // settings (written from UI thread)
    public volatile boolean mirror = false;
    public volatile int rotSteps = 0;        // extra 90° rotations
    public volatile int qualityLong = 960;   // processing long side in px
    public volatile boolean fit = false;     // false = fill/crop, true = letterbox
    private volatile int camW = 1440, camH = 1080;

    private int viewW = 1, viewH = 1;
    private final long startNanos = System.nanoTime();
    private volatile boolean captureRequested = false;
    private int frames = 0;

    // recording (GL thread only)
    private VideoRecorder recorder;
    private android.opengl.EGLDisplay recDisplay;
    private android.opengl.EGLSurface recSurface;
    private int recW, recH;
    private volatile boolean recording = false;
    private long fpsStart = 0;

    public CameraRenderer(GLSurfaceView view, EffectRegistry registry, LayerStack stack, FaceState face, Callback cb) {
        this.view = view;
        this.registry = registry;
        this.stack = stack;
        this.face = face;
        this.cb = cb;
        this.mainExec = ContextCompat.getMainExecutor(view.getContext());
    }

    public SurfaceTexture getSurfaceTexture() { return surfaceTexture; }

    /** Recompile shaders (after a plugin import/reload). */
    public void invalidatePrograms() { invalidate = true; view.requestRender(); }

    public void requestCapture() { captureRequested = true; view.requestRender(); }

    /** Processing size (portrait unless rotated). */
    public int[] procSize() {
        float shortS = Math.min(camW, camH), longS = Math.max(camW, camH);
        float aspect = shortS / longS; // < 1
        int L = qualityLong;
        int S = Math.round(L * aspect / 2f) * 2;
        boolean landscape = (rotSteps & 1) == 1;
        return landscape ? new int[]{L, S} : new int[]{S, L};
    }

    // ---- recording ----
    public boolean isRecording() { return recording; }

    public void startRecording(final VideoRecorder r, final boolean audio) {
        if (recording) return;
        recording = true;
        view.queueEvent(() -> beginRecording(r, audio));
        view.requestRender();
    }

    /** Stops recording; done (optional) runs on the GL thread once the encoder is drained. */
    public void stopRecording(final Runnable done) {
        view.queueEvent(() -> {
            endRecording();
            if (done != null) done.run();
        });
        view.requestRender();
    }

    private void beginRecording(VideoRecorder r, boolean audio) {
        try {
            int[] ps = procSize();
            recW = Math.max(16, (ps[0] / 16) * 16);
            recH = Math.max(16, (ps[1] / 16) * 16);
            Surface s = r.start(recW, recH, audio);
            android.opengl.EGLDisplay dpy = EGL14.eglGetCurrentDisplay();
            android.opengl.EGLContext ctx = EGL14.eglGetCurrentContext();
            int[] cfgId = new int[1];
            EGL14.eglQueryContext(dpy, ctx, EGL14.EGL_CONFIG_ID, cfgId, 0);
            int[] attribs = {EGL14.EGL_CONFIG_ID, cfgId[0], EGL14.EGL_NONE};
            android.opengl.EGLConfig[] cfgs = new android.opengl.EGLConfig[1];
            int[] num = new int[1];
            if (!EGL14.eglChooseConfig(dpy, attribs, 0, cfgs, 0, 1, num, 0) || num[0] < 1) {
                throw new IllegalStateException("No EGL config for recording");
            }
            android.opengl.EGLSurface es = EGL14.eglCreateWindowSurface(dpy, cfgs[0], s, new int[]{EGL14.EGL_NONE}, 0);
            if (es == null || es == EGL14.EGL_NO_SURFACE) throw new IllegalStateException("Cannot create encoder surface");
            recDisplay = dpy;
            recSurface = es;
            recorder = r;
            main.post(() -> cb.onRecordingStateChanged(true, null));
        } catch (Exception e) {
            recording = false;
            recorder = null;
            recSurface = null;
            final VideoRecorder dead = r;
            new Thread(dead::finish).start();
            final String msg = e.getMessage();
            main.post(() -> cb.onRecordingStateChanged(false, msg == null ? "Recording failed" : msg));
        }
    }

    private void endRecording() {
        if (recorder == null) {
            recording = false;
            return;
        }
        recorder.drainVideo(true);
        if (recSurface != null) EGL14.eglDestroySurface(recDisplay, recSurface);
        recSurface = null;
        final VideoRecorder r = recorder;
        recorder = null;
        recording = false;
        new Thread(r::finish, "rec-finish").start();
        main.post(() -> cb.onRecordingStateChanged(false, null));
    }

    private void drawToRecorder(Fbo src) {
        if (recorder == null || recSurface == null) return;
        android.opengl.EGLDisplay dpy = EGL14.eglGetCurrentDisplay();
        android.opengl.EGLContext ctx = EGL14.eglGetCurrentContext();
        android.opengl.EGLSurface draw = EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW);
        android.opengl.EGLSurface read = EGL14.eglGetCurrentSurface(EGL14.EGL_READ);
        if (!EGL14.eglMakeCurrent(dpy, recSurface, recSurface, ctx)) return;
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, recW, recH);
        GLES20.glUseProgram(blitProg.id);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, src.tex);
        GLES20.glUniform1i(blitProg.loc("uTex"), 0);
        GLES20.glUniform2f(blitProg.loc("uScale"), 1f, 1f);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        EGLExt.eglPresentationTimeANDROID(dpy, recSurface, System.nanoTime() - recorder.getStartNanos());
        EGL14.eglSwapBuffers(dpy, recSurface);
        EGL14.eglMakeCurrent(dpy, draw, read, ctx);
        recorder.drainVideo(false);
    }

    // ---- camera surface (called on main thread by CameraX) ----
    public void provideSurface(SurfaceRequest request) {
        SurfaceTexture st = surfaceTexture;
        if (st == null) {
            request.willNotProvideSurface();
            return;
        }
        Size res = request.getResolution();
        camW = res.getWidth();
        camH = res.getHeight();
        st.setDefaultBufferSize(res.getWidth(), res.getHeight());
        final Surface surface = new Surface(st);
        request.provideSurface(surface, mainExec, result -> surface.release());
    }

    @Override
    public void onFrameAvailable(SurfaceTexture st) {
        view.requestRender();
    }

    // ---- GL ----
    @Override
    public void onSurfaceCreated(GL10 unused, EGLConfig config) {
        programs.clear();
        failed.clear();
        history.clear();
        if (recorder != null) {
            final VideoRecorder r = recorder;
            recorder = null;
            recSurface = null;
            recording = false;
            new Thread(r::finish).start();
        }
        fboA = null;
        fboB = null;

        float[] v = {-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f};
        quad = ByteBuffer.allocateDirect(v.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quad.put(v).position(0);

        int[] t = new int[1];
        GLES20.glGenTextures(1, t, 0);
        oesTex = t[0];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

        oesProg = new Prog(link(VS, OES_FS, null));
        blitProg = new Prog(link(VS, BLIT_FS, null));

        SurfaceTexture st = new SurfaceTexture(oesTex);
        st.setOnFrameAvailableListener(this);
        SurfaceTexture old = surfaceTexture;
        surfaceTexture = st;
        if (old != null) old.release();
        main.post(cb::onSurfaceTextureReady);
    }

    @Override
    public void onSurfaceChanged(GL10 unused, int w, int h) {
        viewW = Math.max(w, 1);
        viewH = Math.max(h, 1);
    }

    @Override
    public void onDrawFrame(GL10 unused) {
        SurfaceTexture st = surfaceTexture;
        if (st == null) return;
        try {
            st.updateTexImage();
        } catch (RuntimeException e) {
            return;
        }
        st.getTransformMatrix(texMatrix);

        if (invalidate) {
            invalidate = false;
            for (Prog p : programs.values()) GLES20.glDeleteProgram(p.id);
            programs.clear();
            failed.clear();
        }

        int[] ps = procSize();
        int pw = ps[0], ph = ps[1];
        if (fboA == null || fboA.w != pw || fboA.h != ph) {
            if (fboA != null) fboA.release();
            if (fboB != null) fboB.release();
            for (Fbo f : history.values()) f.release();
            history.clear();
            fboA = new Fbo(pw, ph);
            fboB = new Fbo(pw, ph);
        }

        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, quad);

        // ---- pass 0: camera -> fboA ----
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboA.fbo);
        GLES20.glViewport(0, 0, pw, ph);
        GLES20.glUseProgram(oesProg.id);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex);
        GLES20.glUniform1i(oesProg.loc("uTex"), 0);
        GLES20.glUniformMatrix4fv(oesProg.loc("uTexMatrix"), 1, false, texMatrix, 0);
        GLES20.glUniform1f(oesProg.loc("uMirror"), mirror ? 1f : 0f);
        GLES20.glUniform1f(oesProg.loc("uRot"), (float) (rotSteps * Math.PI / 2.0));
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);

        Fbo cur = fboA, other = fboB;
        float time = (System.nanoTime() - startNanos) / 1e9f;
        face.step();
        float[] fc = face.cur;

        List<Layer> layers = stack.snapshot();
        Set<Long> alive = new HashSet<>();
        for (Layer layer : layers) {
            if (!layer.enabled) continue;
            EffectDef d = registry.get(layer.effectId);
            if (d == null) continue;
            Prog p = program(d);
            if (p == null) continue;

            Fbo hist = null;
            if (d.feedback) {
                alive.add(layer.uid);
                hist = history.get(layer.uid);
                if (hist == null) {
                    hist = new Fbo(pw, ph);
                    history.put(layer.uid, hist);
                }
            }

            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, other.fbo);
            GLES20.glViewport(0, 0, pw, ph);
            GLES20.glUseProgram(p.id);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cur.tex);
            GLES20.glUniform1i(p.loc("uInput"), 0);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, hist != null ? hist.tex : cur.tex);
            GLES20.glUniform1i(p.loc("uPrev"), 1);
            GLES20.glUniform2f(p.loc("uResolution"), pw, ph);
            GLES20.glUniform1f(p.loc("uTime"), time);
            GLES20.glUniform1f(p.loc("uOpacity"), layer.opacity);
            GLES20.glUniform1f(p.loc("uBlend"), layer.blend);
            GLES20.glUniform1f(p.loc("uFace"), face.presence);
            GLES20.glUniform2f(p.loc("uEyeL"), fc[0], fc[1]);
            GLES20.glUniform2f(p.loc("uEyeR"), fc[2], fc[3]);
            GLES20.glUniform2f(p.loc("uNose"), fc[4], fc[5]);
            GLES20.glUniform2f(p.loc("uMouth"), fc[6], fc[7]);
            GLES20.glUniform4f(p.loc("uFaceRect"), fc[8], fc[9], fc[10], fc[11]);
            for (EffectDef.Param prm : d.params) {
                GLES20.glUniform1f(p.loc(prm.name), layer.get(prm));
            }
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);

            if (hist != null) {
                // remember this frame for next time
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, hist.fbo);
                GLES20.glUseProgram(blitProg.id);
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, other.tex);
                GLES20.glUniform1i(blitProg.loc("uTex"), 0);
                GLES20.glUniform2f(blitProg.loc("uScale"), 1f, 1f);
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
            }

            Fbo tmp = cur;
            cur = other;
            other = tmp;
        }
        // drop history of removed / disabled layers
        Iterator<Map.Entry<Long, Fbo>> it = history.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, Fbo> e = it.next();
            if (!alive.contains(e.getKey())) {
                e.getValue().release();
                it.remove();
            }
        }

        if (captureRequested) {
            captureRequested = false;
            capture(cur);
        }

        drawToRecorder(cur);

        // ---- to screen ----
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, viewW, viewH);
        GLES20.glClearColor(0f, 0f, 0f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        GLES20.glUseProgram(blitProg.id);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cur.tex);
        GLES20.glUniform1i(blitProg.loc("uTex"), 0);
        float screenA = viewW / (float) viewH;
        float texA = pw / (float) ph;
        float sx = 1f, sy = 1f;
        if (!fit) {
            if (screenA < texA) sx = screenA / texA; else sy = texA / screenA;
        } else {
            if (screenA < texA) sy = texA / screenA; else sx = screenA / texA;
        }
        GLES20.glUniform2f(blitProg.loc("uScale"), sx, sy);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);

        frames++;
        long now = System.nanoTime();
        if (fpsStart == 0) fpsStart = now;
        if (now - fpsStart > 1_000_000_000L) {
            final float fps = frames * 1e9f / (now - fpsStart);
            frames = 0;
            fpsStart = now;
            final int fw = pw, fh = ph;
            main.post(() -> cb.onStats(fps, fw, fh));
        }
    }

    /** Fraction of the processed image visible on screen (for mapping touches / HUD). */
    public float[] visibleScale() {
        int[] ps = procSize();
        float screenA = viewW / (float) viewH;
        float texA = ps[0] / (float) ps[1];
        if (fit) return new float[]{1f, 1f};
        return screenA < texA ? new float[]{screenA / texA, 1f} : new float[]{1f, texA / screenA};
    }

    private void capture(Fbo src) {
        final int w = src.w, h = src.h;
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, src.fbo);
        final ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
        GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf);
        new Thread(() -> {
            buf.rewind();
            Bitmap raw = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            raw.copyPixelsFromBuffer(buf);
            Matrix m = new Matrix();
            m.preScale(1f, -1f);
            Bitmap flipped = Bitmap.createBitmap(raw, 0, 0, w, h, m, false);
            raw.recycle();
            cb.onCaptured(flipped);
        }, "capture").start();
    }

    private Prog program(EffectDef d) {
        Prog p = programs.get(d.id);
        if (p != null) return p;
        if (failed.contains(d.id)) return null;
        final String[] err = new String[1];
        int id = link(VS, registry.buildFragment(d), err);
        if (id == 0) {
            failed.add(d.id);
            final String name = d.name;
            final String log = err[0] == null ? "unknown error" : err[0];
            main.post(() -> cb.onShaderError(name, log));
            return null;
        }
        p = new Prog(id);
        programs.put(d.id, p);
        return p;
    }

    private static int compile(int type, String src, String[] err) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) {
            String log = GLES20.glGetShaderInfoLog(s);
            GLES20.glDeleteShader(s);
            if (err != null) err[0] = log;
            else throw new RuntimeException("Shader compile failed: " + log);
            return 0;
        }
        return s;
    }

    private static int link(String vs, String fs, String[] err) {
        int v = compile(GLES20.GL_VERTEX_SHADER, vs, err);
        if (v == 0) return 0;
        int f = compile(GLES20.GL_FRAGMENT_SHADER, fs, err);
        if (f == 0) {
            GLES20.glDeleteShader(v);
            return 0;
        }
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, v);
        GLES20.glAttachShader(p, f);
        GLES20.glBindAttribLocation(p, 0, "aPos");
        GLES20.glLinkProgram(p);
        GLES20.glDeleteShader(v);
        GLES20.glDeleteShader(f);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) {
            String log = GLES20.glGetProgramInfoLog(p);
            GLES20.glDeleteProgram(p);
            if (err != null) err[0] = log;
            else throw new RuntimeException("Program link failed: " + log);
            return 0;
        }
        return p;
    }
}
