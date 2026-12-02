package com.criticalreality.neoncam;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Ordered filter stack. Index 0 is the bottom (applied first, right after the camera);
 * the last layer is applied last. Safe to read from the GL thread while the UI edits it.
 */
public class LayerStack {
    public interface Listener { void onStackChanged(); }

    private final CopyOnWriteArrayList<Layer> layers = new CopyOnWriteArrayList<>();
    private final List<Listener> listeners = new ArrayList<>();
    private final EffectRegistry registry;

    public LayerStack(EffectRegistry registry) { this.registry = registry; }

    public void addListener(Listener l) { listeners.add(l); }

    private void changed() { for (Listener l : listeners) l.onStackChanged(); }

    public List<Layer> snapshot() { return new ArrayList<>(layers); }

    public int size() { return layers.size(); }

    public int enabledCount() {
        int n = 0;
        for (Layer l : layers) if (l.enabled) n++;
        return n;
    }

    public Layer add(String effectId) {
        Layer l = new Layer(effectId);
        layers.add(l);
        changed();
        return l;
    }

    public void remove(Layer l) { layers.remove(l); changed(); }

    public void duplicate(Layer l) {
        int i = layers.indexOf(l);
        if (i < 0) return;
        layers.add(i + 1, l.copy());
        changed();
    }

    /** dir = +1 moves the layer up (applied later), -1 down. */
    public void move(Layer l, int dir) {
        int i = layers.indexOf(l);
        int j = i + dir;
        if (i < 0 || j < 0 || j >= layers.size()) return;
        layers.remove(i);
        layers.add(j, l);
        changed();
    }

    public void clear() { layers.clear(); changed(); }

    public void notifyChanged() { changed(); }

    public boolean needsFace() {
        for (Layer l : layers) {
            if (!l.enabled) continue;
            EffectDef d = registry.get(l.effectId);
            if (d != null && d.face) return true;
        }
        return false;
    }

    public JSONObject toJson(String name) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("name", name);
        JSONArray arr = new JSONArray();
        for (Layer l : layers) arr.put(l.toJson());
        o.put("layers", arr);
        return o;
    }

    public void loadJson(JSONObject o) {
        List<Layer> list = new ArrayList<>();
        JSONArray arr = o.optJSONArray("layers");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject lo = arr.optJSONObject(i);
                if (lo == null) continue;
                Layer l = Layer.fromJson(lo);
                if (registry.get(l.effectId) != null) list.add(l);
            }
        }
        layers.clear();
        layers.addAll(list);
        changed();
    }
}
