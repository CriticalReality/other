package com.criticalreality.neoncam;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Saved filter stacks ("scenes", like OBS scenes). Built-ins live in assets/scenes. */
public class SceneStore {
    public static class Scene {
        public String name;
        public JSONObject json;
        public boolean builtin;
        public File file;
    }

    private final Context ctx;

    public SceneStore(Context ctx) { this.ctx = ctx.getApplicationContext(); }

    public File userDir() {
        File d = new File(ctx.getFilesDir(), "scenes");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public List<Scene> list() {
        List<Scene> out = new ArrayList<>();
        try {
            String[] files = ctx.getAssets().list("scenes");
            if (files != null) {
                Arrays.sort(files);
                for (String f : files) {
                    if (!f.endsWith(".json")) continue;
                    try (InputStream in = ctx.getAssets().open("scenes/" + f)) {
                        Scene s = new Scene();
                        s.json = new JSONObject(EffectRegistry.readAll(in));
                        s.name = s.json.optString("name", f);
                        s.builtin = true;
                        out.add(s);
                    } catch (Exception ignored) { }
                }
            }
        } catch (IOException ignored) { }
        File[] user = userDir().listFiles();
        if (user != null) {
            Arrays.sort(user);
            for (File f : user) {
                if (!f.getName().endsWith(".json")) continue;
                try {
                    Scene s = new Scene();
                    s.json = new JSONObject(EffectRegistry.readFile(f));
                    s.name = s.json.optString("name", f.getName());
                    s.file = f;
                    out.add(s);
                } catch (Exception ignored) { }
            }
        }
        return out;
    }

    public void save(String name, JSONObject json) throws IOException {
        String safe = name.toLowerCase().replaceAll("[^a-z0-9_]+", "_");
        if (safe.isEmpty()) safe = "scene";
        File f = new File(userDir(), safe + ".json");
        try (FileOutputStream os = new FileOutputStream(f)) {
            os.write(json.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    public void delete(Scene s) {
        if (s.file != null) s.file.delete();
    }
}
