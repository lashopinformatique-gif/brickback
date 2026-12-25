package io.github.brickback;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** An SBrick known to the app, with the names given to its outputs. */
final class Brick {
    final String address;
    String name;
    final String[] ports = {"", "", "", ""};
    /** Only when a password was set on the SBrick. */
    String password = "";

    Brick(String address, String name) {
        this.address = address;
        this.name = name;
    }

    JSONObject toJson() throws JSONException {
        JSONArray a = new JSONArray();
        for (String s : ports) a.put(s);
        return new JSONObject().put("address", address).put("name", name).put("ports", a).put("password", password);
    }

    static Brick fromJson(JSONObject o) throws JSONException {
        Brick b = new Brick(o.getString("address"), o.optString("name", "SBrick"));
        JSONArray a = o.optJSONArray("ports");
        for (int i = 0; a != null && i < 4; i++) b.ports[i] = a.optString(i);
        b.password = o.optString("password");
        return b;
    }
}
