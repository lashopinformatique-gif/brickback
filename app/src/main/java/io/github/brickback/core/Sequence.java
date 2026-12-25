package io.github.brickback.core;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** A list of steps played one after the other: set an output, wait, play a sound. */
public final class Sequence {
    public enum Kind { SET, WAIT, SOUND }

    public static final class Step {
        public Kind kind;
        public int slot, port;
        public int power = 100;
        public int ms = 1000;
        public String sound = "whistle";

        public Step(Kind kind) { this.kind = kind; }
    }

    public String id;
    public String name = "";
    public boolean loop;
    public final List<Step> steps = new ArrayList<>();

    public Sequence(String id) { this.id = id; }

    public JSONObject toJson() throws JSONException {
        JSONArray arr = new JSONArray();
        for (Step s : steps) {
            JSONObject o = new JSONObject().put("kind", s.kind.name());
            if (s.kind == Kind.SET) o.put("slot", s.slot).put("port", s.port).put("power", s.power);
            else if (s.kind == Kind.WAIT) o.put("ms", s.ms);
            else o.put("sound", s.sound);
            arr.put(o);
        }
        return new JSONObject().put("id", id).put("name", name).put("loop", loop).put("steps", arr);
    }

    static Sequence fromJson(JSONObject o) throws JSONException {
        Sequence q = new Sequence(o.getString("id"));
        q.name = o.optString("name");
        q.loop = o.optBoolean("loop");
        JSONArray arr = o.optJSONArray("steps");
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject so = arr.getJSONObject(i);
            Step s = new Step(Kind.valueOf(so.getString("kind")));
            s.slot = Math.max(0, so.optInt("slot"));
            s.port = Target.clamp(so.optInt("port"), 0, 3);
            s.power = Target.clamp(so.optInt("power", 100), -100, 100);
            s.ms = Target.clamp(so.optInt("ms", 1000), 50, 600_000);
            s.sound = so.optString("sound", "whistle");
            q.steps.add(s);
        }
        return q;
    }
}
