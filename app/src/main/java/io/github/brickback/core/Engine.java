package io.github.brickback.core;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turns what is touched into power on each output.
 *
 * Several controls may share an output: their values are added, then limited to 100 %.
 * No Android code here, so it can be tested on its own.
 */
public final class Engine {
    /** Where sounds go. The key identifies who started the sound, so it can be stopped. */
    public interface Speaker {
        void play(String key, String sound, boolean loop);
        void stop(String key);
    }

    /** Time for a "soft" slider to go from 0 to 100 %. */
    static final long SOFT_MS = 2000;

    private static final class State {
        float x, y;         // wanted, -1..1
        float eased;        // what a soft slider has reached
        boolean on;
    }

    private static final class Run {
        final Sequence seq;
        int next;
        long until;
        final Map<Integer, Integer> outputs = new HashMap<>(); // slot * 4 + port -> percent
        Run(Sequence seq) { this.seq = seq; }
    }

    private final Profile profile;
    private final Speaker speaker;
    private final Map<String, State> states = new HashMap<>();
    private final Map<String, Run> runs = new LinkedHashMap<>();
    private long last = -1;

    public Engine(Profile profile, Speaker speaker) {
        this.profile = profile;
        this.speaker = speaker;
        for (Control c : profile.controls) states.put(c.id, new State());
    }

    private State state(Control c) {
        State s = states.get(c.id);
        if (s == null) { s = new State(); states.put(c.id, s); }
        return s;
    }

    public float x(Control c) { return state(c).x; }
    public float y(Control c) { return state(c).y; }

    public boolean isOn(Control c) {
        if (c.action == Control.Action.SEQUENCE) return runs.containsKey(c.sequence);
        return state(c).on;
    }

    /** Slider: only y counts. Joystick: x to the right, y up. */
    public void move(Control c, float x, float y) {
        State s = state(c);
        s.x = limit(x);
        s.y = limit(y);
        if (c.type == Control.Type.SLIDER && c.forwardOnly) s.y = Math.max(0, s.y);
    }

    public void release(Control c) {
        if (c.type == Control.Type.JOYSTICK || (c.type == Control.Type.SLIDER && c.spring)) move(c, 0, 0);
    }

    /** Button pressed or released. */
    public void press(Control c, boolean down, long now) {
        State s = state(c);
        switch (c.action) {
            case OUTPUT:
                if (c.toggle) { if (down) s.on = !s.on; } else s.on = down;
                break;
            case SOUND:
                if (!down) return;
                if (c.loop) {
                    s.on = !s.on;
                    if (s.on) speaker.play(c.id, c.sound, true); else speaker.stop(c.id);
                } else {
                    speaker.play(c.id, c.sound, false);
                }
                break;
            default:
                if (!down) return;
                if (runs.containsKey(c.sequence)) stopSequence(c.sequence);
                else startSequence(c.sequence, now);
        }
    }

    public void startSequence(String id, long now) {
        Sequence q = profile.sequence(id);
        if (q == null || q.steps.isEmpty()) return;
        Run r = new Run(q);
        r.until = now;
        runs.put(id, r);
        advance(r, now);
    }

    public void stopSequence(String id) {
        if (runs.remove(id) != null) speaker.stop("seq:" + id);
    }

    /** Everything to zero, at once. */
    public void stopAll() {
        for (State s : states.values()) { s.x = 0; s.y = 0; s.eased = 0; }
        for (Control c : profile.controls) {
            State s = state(c);
            if (c.action == Control.Action.SOUND) speaker.stop(c.id);
            s.on = false;
        }
        for (Iterator<String> it = runs.keySet().iterator(); it.hasNext(); ) {
            speaker.stop("seq:" + it.next());
            it.remove();
        }
    }

    /** Puts back to zero whatever drives this slot, so nothing restarts by itself after a lost connection. */
    public void stopSlot(int slot) {
        for (Control c : profile.controls) {
            if (!drives(c, slot)) continue;
            State s = state(c);
            s.x = 0; s.y = 0; s.eased = 0;
            if (c.type == Control.Type.BUTTON && c.action == Control.Action.OUTPUT) s.on = false;
        }
        for (Sequence q : profile.sequences) {
            for (Sequence.Step st : q.steps) {
                if (st.kind == Sequence.Kind.SET && st.slot == slot) { stopSequence(q.id); break; }
            }
        }
    }

    private static boolean drives(Control c, int slot) {
        for (Target t : c.a) if (t.slot == slot) return true;
        for (Target t : c.b) if (t.slot == slot) return true;
        return false;
    }

    /** To call regularly: moves sequences and soft sliders forward. */
    public void tick(long now) {
        long dt = last < 0 ? 0 : Math.max(0, now - last);
        last = now;
        for (Control c : profile.controls) {
            if (c.type != Control.Type.SLIDER) continue;
            State s = state(c);
            float step = c.soft ? dt / (float) SOFT_MS : 2;
            if (s.eased < s.y) s.eased = Math.min(s.y, s.eased + step);
            else s.eased = Math.max(s.y, s.eased - step);
        }
        for (Run r : runs.values().toArray(new Run[0])) advance(r, now);
    }

    private void advance(Run r, long now) {
        // At most one full pass per call: a looping sequence without any wait must not hang the app.
        for (int guard = 0; guard <= r.seq.steps.size() && now >= r.until; guard++) {
            if (r.next >= r.seq.steps.size()) {
                if (!r.seq.loop) { stopSequenceKeepSound(r.seq.id); return; }
                r.next = 0;
            }
            Sequence.Step st = r.seq.steps.get(r.next++);
            if (st.kind == Sequence.Kind.SET) r.outputs.put(st.slot * 4 + st.port, st.power);
            else if (st.kind == Sequence.Kind.SOUND) speaker.play("seq:" + r.seq.id, st.sound, false);
            else r.until = Math.max(r.until + st.ms, now); // no drift from one step to the next
        }
    }

    private void stopSequenceKeepSound(String id) { runs.remove(id); }

    /** Power of the 4 ports of a slot, -255..255. */
    public int[] outputs(int slot) {
        float[] v = new float[4];
        for (Control c : profile.controls) {
            State s = state(c);
            switch (c.type) {
                case SLIDER:
                    add(v, c.a, slot, c.soft ? s.eased : s.y);
                    break;
                case JOYSTICK:
                    if (c.tank) {
                        add(v, c.a, slot, limit(s.y + s.x));
                        add(v, c.b, slot, limit(s.y - s.x));
                    } else {
                        add(v, c.a, slot, s.x);
                        add(v, c.b, slot, s.y);
                    }
                    break;
                default:
                    if (c.action == Control.Action.OUTPUT && s.on) add(v, c.a, slot, c.power / 100f);
            }
        }
        for (Run r : runs.values()) {
            for (Map.Entry<Integer, Integer> e : r.outputs.entrySet()) {
                if (e.getKey() / 4 == slot) v[e.getKey() % 4] += e.getValue() / 100f;
            }
        }
        int[] out = new int[4];
        for (int i = 0; i < 4; i++) out[i] = Math.round(limit(v[i]) * 255);
        return out;
    }

    private static void add(float[] v, Iterable<Target> targets, int slot, float value) {
        for (Target t : targets) {
            if (t.slot == slot) v[t.port] += (t.invert ? -value : value) * t.max / 100f;
        }
    }

    private static float limit(float f) { return Math.max(-1, Math.min(1, f)); }
}
