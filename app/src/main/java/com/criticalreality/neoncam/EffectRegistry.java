package com.criticalreality.neoncam;

import android.content.Context;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Loads built-in effects from assets/effects and user plugins from the plugins folder. */
public class EffectRegistry {
    private static final String TAG = "NeonCam";
    public static final String[] CATEGORY_ORDER = {"Stylize", "Face", "Color", "Retro", "Glitch", "Warp", "Motion", "Light"};

    private final Context ctx;
    private volatile Map<String, EffectDef> effects = new LinkedHashMap<>();
    private String prelude = "";
    private String mainTemplate = "";
    private final List<String> loadErrors = new ArrayList<>();

    public EffectRegistry(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public File pluginDir() {
        File d = ctx.getExternalFilesDir("plugins");
        if (d == null) d = new File(ctx.getFilesDir(), "plugins");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public synchronized void load() {
        loadErrors.clear();
        Map<String, EffectDef> map = new LinkedHashMap<>();
        try {
            prelude = readAsset("shaders/prelude.glsl");
            mainTemplate = readAsset("shaders/main.glsl");
            String[] files = ctx.getAssets().list("effects");
            if (files != null) {
                Arrays.sort(files);
                for (String f : files) {
                    if (!f.endsWith(".glsl")) continue;
                    String id = f.substring(0, f.length() - 5);
                    try {
                        EffectDef d = EffectDef.parse(id, readAsset("effects/" + f), true);
                        map.put(d.id, d);
                    } catch (Exception e) {
                        loadErrors.add(f + ": " + e.getMessage());
                    }
                }
            }
        } catch (IOException e) {
            Log.e(TAG, "asset load failed", e);
        }
        File[] plugins = pluginDir().listFiles();
        if (plugins != null) {
            Arrays.sort(plugins);
            for (File f : plugins) {
                if (!f.getName().endsWith(".glsl")) continue;
                String id = f.getName().substring(0, f.getName().length() - 5);
                try {
                    EffectDef d = EffectDef.parse(id, readFile(f), false);
                    map.put(d.id, d); // plugins may override built-ins with the same id
                } catch (Exception e) {
                    loadErrors.add(f.getName() + ": " + e.getMessage());
                }
            }
        }
        effects = map;
    }

    public List<String> getLoadErrors() { return new ArrayList<>(loadErrors); }

    public EffectDef get(String id) { return effects.get(id); }

    public List<EffectDef> all() { return new ArrayList<>(effects.values()); }

    /** Categories in display order: known ones first, then any plugin-defined ones. */
    public List<String> categories() {
        List<String> out = new ArrayList<>();
        for (String c : CATEGORY_ORDER) {
            for (EffectDef d : effects.values()) if (d.category.equals(c)) { out.add(c); break; }
        }
        List<String> extra = new ArrayList<>();
        for (EffectDef d : effects.values()) {
            if (!out.contains(d.category) && !extra.contains(d.category)) extra.add(d.category);
        }
        Collections.sort(extra);
        out.addAll(extra);
        return out;
    }

    /** Full fragment shader source for an effect. */
    public String buildFragment(EffectDef d) {
        StringBuilder sb = new StringBuilder(prelude.length() + d.code.length() + mainTemplate.length() + 256);
        sb.append(prelude).append('\n');
        for (EffectDef.Param p : d.params) sb.append("uniform float ").append(p.name).append(";\n");
        sb.append(d.code).append('\n');
        sb.append(mainTemplate);
        return sb.toString();
    }

    private String readAsset(String path) throws IOException {
        try (InputStream in = ctx.getAssets().open(path)) {
            return readAll(in);
        }
    }

    public static String readFile(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            return readAll(in);
        }
    }

    public static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }
}
