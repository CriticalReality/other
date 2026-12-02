package com.criticalreality.neoncam;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** One entry in the filter stack (like an OBS source filter). */
public class Layer {
    public static final String[] BLEND_NAMES = {"Normal", "Add", "Multiply", "Screen", "Overlay", "Difference", "Lighten", "Darken"};
    private static final AtomicLong NEXT = new AtomicLong(1);

    public final long uid = NEXT.getAndIncrement();
    public final String effectId;
    public volatile boolean enabled = true;
    public volatile float opacity = 1f;
    public volatile int blend = 0;
    public final Map<String, Float> values = new ConcurrentHashMap<>();

    public Layer(String effectId) {
        this.effectId = effectId;
    }

    public float get(EffectDef.Param p) {
        Float v = values.get(p.name);
        return v == null ? p.def : v;
    }

    public void set(EffectDef.Param p, float v) {
        values.put(p.name, p.clamp(v));
    }

    public Layer copy() {
        Layer l = new Layer(effectId);
        l.enabled = enabled;
        l.opacity = opacity;
        l.blend = blend;
        l.values.putAll(values);
        return l;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("effect", effectId);
        o.put("enabled", enabled);
        o.put("opacity", (double) opacity);
        o.put("blend", blend);
        JSONObject p = new JSONObject();
        for (Map.Entry<String, Float> e : values.entrySet()) p.put(e.getKey(), (double) e.getValue());
        o.put("params", p);
        return o;
    }

    public static Layer fromJson(JSONObject o) {
        Layer l = new Layer(o.optString("effect", ""));
        l.enabled = o.optBoolean("enabled", true);
        l.opacity = (float) o.optDouble("opacity", 1.0);
        l.blend = Math.max(0, Math.min(BLEND_NAMES.length - 1, o.optInt("blend", 0)));
        JSONObject p = o.optJSONObject("params");
        if (p != null) {
            Iterator<String> it = p.keys();
            while (it.hasNext()) {
                String k = it.next();
                l.values.put(k, (float) p.optDouble(k, 0.0));
            }
        }
        return l;
    }
}
