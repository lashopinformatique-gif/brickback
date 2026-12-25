package io.github.brickback.core;

import org.json.JSONException;
import org.json.JSONObject;

/** One physical output: which SBrick of the model (slot), which port (0..3), and how to drive it. */
public final class Target {
    public int slot;
    public int port;
    public boolean invert;
    /** Highest power allowed on this output, in percent. */
    public int max = 100;

    public Target(int slot, int port) {
        this.slot = slot;
        this.port = port;
    }

    public JSONObject toJson() throws JSONException {
        return new JSONObject().put("slot", slot).put("port", port).put("invert", invert).put("max", max);
    }

    static Target fromJson(JSONObject o) {
        Target t = new Target(Math.max(0, o.optInt("slot")), clamp(o.optInt("port"), 0, 3));
        t.invert = o.optBoolean("invert");
        t.max = clamp(o.optInt("max", 100), 0, 100);
        return t;
    }

    static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}
