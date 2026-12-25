package io.github.brickback.core;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Something you touch on the board: a slider, a joystick or a button. */
public final class Control {
    public enum Type { SLIDER, JOYSTICK, BUTTON }
    public enum Action { OUTPUT, SOUND, SEQUENCE }

    public String id;
    public Type type;
    /** Position and size, in studs. */
    public int x, y, w, h;
    public String label = "";
    /** Index in the brick colour palette. */
    public int color;

    // Slider
    /** Goes back to zero when released. */
    public boolean spring;
    /** 0..100 instead of -100..100. */
    public boolean forwardOnly;
    /** Speeds up and slows down gradually. */
    public boolean soft;

    // Joystick
    /** Mixes both axes for vehicles steered by their tracks. */
    public boolean tank;

    // Button
    public Action action = Action.OUTPUT;
    public boolean toggle;
    public int power = 100;
    public String sound = "whistle";
    public boolean loop;
    public String sequence = "";

    /** Slider and button: outputs. Joystick: left/right axis, or left track in tank mode. */
    public final List<Target> a = new ArrayList<>();
    /** Joystick only: up/down axis, or right track in tank mode. */
    public final List<Target> b = new ArrayList<>();

    // Gamepad
    /** Android key code, 0 = none. */
    public int padKey;
    /** Slider: LX, LY, RX, RY or TRIGGERS. Joystick: L or R. Empty = none. */
    public String padAxis = "";

    public Control(String id, Type type) {
        this.id = id;
        this.type = type;
    }

    public boolean vertical() { return h >= w; }

    public boolean overlaps(Control o) {
        return o != this && x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject().put("id", id).put("type", type.name())
                .put("x", x).put("y", y).put("w", w).put("h", h)
                .put("label", label).put("color", color)
                .put("a", targets(a)).put("padKey", padKey).put("padAxis", padAxis);
        switch (type) {
            case SLIDER:
                o.put("spring", spring).put("forwardOnly", forwardOnly).put("soft", soft);
                break;
            case JOYSTICK:
                o.put("tank", tank).put("b", targets(b));
                break;
            default:
                o.put("action", action.name()).put("toggle", toggle).put("power", power)
                        .put("sound", sound).put("loop", loop).put("sequence", sequence);
        }
        return o;
    }

    static Control fromJson(JSONObject o) throws JSONException {
        Control c = new Control(o.getString("id"), Type.valueOf(o.getString("type")));
        c.x = Math.max(0, o.getInt("x"));
        c.y = Math.max(0, o.getInt("y"));
        c.w = Math.max(2, o.getInt("w"));
        c.h = Math.max(2, o.getInt("h"));
        c.label = o.optString("label");
        c.color = Math.max(0, o.optInt("color"));
        c.spring = o.optBoolean("spring");
        c.forwardOnly = o.optBoolean("forwardOnly");
        c.soft = o.optBoolean("soft");
        c.tank = o.optBoolean("tank");
        c.action = Action.valueOf(o.optString("action", "OUTPUT"));
        c.toggle = o.optBoolean("toggle");
        c.power = Target.clamp(o.optInt("power", 100), -100, 100);
        c.sound = o.optString("sound", "whistle");
        c.loop = o.optBoolean("loop");
        c.sequence = o.optString("sequence");
        c.padKey = o.optInt("padKey");
        c.padAxis = o.optString("padAxis");
        read(o.optJSONArray("a"), c.a);
        read(o.optJSONArray("b"), c.b);
        return c;
    }

    private static JSONArray targets(List<Target> list) throws JSONException {
        JSONArray out = new JSONArray();
        for (Target t : list) out.put(t.toJson());
        return out;
    }

    private static void read(JSONArray in, List<Target> out) throws JSONException {
        for (int i = 0; in != null && i < in.length(); i++) out.add(Target.fromJson(in.getJSONObject(i)));
    }
}
