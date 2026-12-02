package com.criticalreality.neoncam;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An effect = one GLSL fragment snippet plus metadata parsed from "// @key value" header lines.
 * Built-in effects and user plugins use exactly the same format.
 */
public class EffectDef {

    public static class Param {
        public String name;
        public String label;
        public float min;
        public float max;
        public float def;
        public float step;        // 0 = continuous
        public String[] options;  // non-null => option (cycle) param

        public boolean isOption() { return options != null; }

        public float clamp(float v) {
            if (isOption()) {
                int n = options.length;
                int i = Math.round(v);
                if (i < 0) i = 0;
                if (i >= n) i = n - 1;
                return i;
            }
            float r = Math.max(min, Math.min(max, v));
            if (step > 0) r = min + Math.round((r - min) / step) * step;
            return r;
        }
    }

    public String id;
    public String name;
    public String category = "Misc";
    public String desc = "";
    public String code;
    public boolean feedback;
    public boolean face;
    public boolean builtin;
    public final List<Param> params = new ArrayList<>();

    private static final Pattern KEY = Pattern.compile("^(\\w+)\\s*(.*)$");
    private static final Pattern PARAM = Pattern.compile("^(\\w+)\\s+\"([^\"]*)\"\\s+(.*)$");
    private static final Pattern IDENT = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*$");

    public Param param(String n) {
        for (Param p : params) if (p.name.equals(n)) return p;
        return null;
    }

    public static EffectDef parse(String fallbackId, String text, boolean builtin) {
        EffectDef d = new EffectDef();
        d.id = fallbackId;
        d.name = fallbackId;
        d.builtin = builtin;
        d.code = text;
        String[] lines = text.split("\n");
        for (String raw : lines) {
            String line = raw.trim();
            if (!line.startsWith("// @")) continue;
            Matcher m = KEY.matcher(line.substring(4));
            if (!m.matches()) continue;
            String key = m.group(1);
            String rest = m.group(2).trim();
            switch (key) {
                case "name": d.name = rest; break;
                case "id": if (IDENT.matcher(rest).matches()) d.id = rest; break;
                case "category": d.category = rest; break;
                case "desc": d.desc = rest; break;
                case "feedback": d.feedback = true; break;
                case "face": d.face = true; break;
                case "param":
                case "option": {
                    Matcher pm = PARAM.matcher(rest);
                    if (!pm.matches()) throw new IllegalArgumentException("Bad @" + key + " line: " + line);
                    Param p = new Param();
                    p.name = pm.group(1);
                    p.label = pm.group(2);
                    if (!p.name.startsWith("u")) throw new IllegalArgumentException("Param names must start with 'u': " + p.name);
                    String[] toks = pm.group(3).trim().split("\\s+");
                    try {
                        if (key.equals("param")) {
                            if (toks.length < 3) throw new IllegalArgumentException("@param needs min max default: " + line);
                            p.min = Float.parseFloat(toks[0]);
                            p.max = Float.parseFloat(toks[1]);
                            p.def = Float.parseFloat(toks[2]);
                            p.step = toks.length > 3 ? Float.parseFloat(toks[3]) : 0f;
                        } else {
                            p.options = toks[0].split("\\|");
                            p.min = 0;
                            p.max = p.options.length - 1;
                            p.step = 1;
                            p.def = toks.length > 1 ? Float.parseFloat(toks[1]) : 0f;
                        }
                    } catch (NumberFormatException e) {
                        throw new IllegalArgumentException("Bad number in: " + line);
                    }
                    d.params.add(p);
                    break;
                }
                default: break;
            }
        }
        if (!text.contains("effect(")) throw new IllegalArgumentException("Missing 'vec4 effect(vec2 uv)' function");
        return d;
    }
}
