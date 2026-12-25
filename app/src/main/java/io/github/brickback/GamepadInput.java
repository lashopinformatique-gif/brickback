package io.github.brickback;

import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.util.HashMap;
import java.util.Map;

/** Reads the sticks, triggers and direction pad of a standard gamepad. */
final class GamepadInput {
    interface Keys { void key(int code, boolean down); }

    static final String[] SLIDER_AXES = {"", "LX", "LY", "RX", "RY", "TRIGGERS"};
    static final String[] STICKS = {"", "L", "R"};

    private final Map<String, Float> now = new HashMap<>(), sent = new HashMap<>();
    private int hatX, hatY, device = -1;

    static boolean isPad(int source) {
        return (source & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                || (source & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                || (source & InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD;
    }

    void read(MotionEvent e, Keys keys) {
        device = e.getDeviceId();
        now.put("LX", clean(e.getAxisValue(MotionEvent.AXIS_X)));
        now.put("LY", clean(-e.getAxisValue(MotionEvent.AXIS_Y)));
        now.put("RX", clean(e.getAxisValue(MotionEvent.AXIS_Z)));
        now.put("RY", clean(-e.getAxisValue(MotionEvent.AXIS_RZ)));
        float right = Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS));
        float left = Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE));
        now.put("TRIGGERS", clean(right - left));
        // Many gamepads report the direction pad as axes: turned into key presses here.
        int hx = Math.round(e.getAxisValue(MotionEvent.AXIS_HAT_X)), hy = Math.round(e.getAxisValue(MotionEvent.AXIS_HAT_Y));
        hat(hatX, hx, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, keys);
        hat(hatY, hy, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, keys);
        hatX = hx;
        hatY = hy;
    }

    private static void hat(int was, int is, int minus, int plus, Keys keys) {
        if (was == is) return;
        if (was != 0) keys.key(was < 0 ? minus : plus, false);
        if (is != 0) keys.key(is < 0 ? minus : plus, true);
    }

    /** Ignores the slight drift of a worn stick, without a jump when leaving the dead zone. */
    static float clean(float v) {
        float a = Math.abs(v);
        return a < 0.12f ? 0 : Math.signum(v) * Math.min(1, (a - 0.12f) / 0.86f);
    }

    /** Only true when the stick itself moved, so it does not fight with a finger on the screen. */
    boolean moved(String axis) {
        Float v = now.get(axis);
        return v != null && Math.abs(v - (sent.containsKey(axis) ? sent.get(axis) : 0f)) > 0.001f;
    }

    float value(String axis) { return now.containsKey(axis) ? now.get(axis) : 0; }

    void done() { sent.putAll(now); }

    boolean lost(int id) {
        if (id != device) return false;
        reset();
        device = -1;
        return true;
    }

    void reset() { hatX = 0; hatY = 0; }
}
