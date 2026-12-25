package io.github.brickback;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import io.github.brickback.core.Control;
import io.github.brickback.core.Engine;
import io.github.brickback.core.Profile;
import io.github.brickback.core.Protocol;
import io.github.brickback.core.Sequence;
import io.github.brickback.core.Target;
import io.github.brickback.core.Templates;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class EngineTest {
    private final List<String> heard = new ArrayList<>();
    private final Engine.Speaker speaker = new Engine.Speaker() {
        @Override public void play(String key, String sound, boolean loop) { heard.add("play " + sound + (loop ? " loop" : "")); }
        @Override public void stop(String key) { heard.add("stop"); }
    };
    private final Profile p = new Profile();

    private Control control(Control.Type t, int port) {
        Control c = new Control(Profile.newId(), t);
        c.a.add(new Target(0, port));
        p.controls.add(c);
        return c;
    }

    private Engine engine() { return new Engine(p, speaker); }

    @Test public void sliderDrivesItsOutput() {
        Control s = control(Control.Type.SLIDER, 2);
        s.spring = true;
        s.a.get(0).max = 50;
        s.a.get(0).invert = true;
        Engine e = engine();
        e.move(s, 0, 1);
        e.tick(0);
        assertArrayEquals(new int[]{0, 0, -128, 0}, abs1(e.outputs(0), -128, 2));
        e.release(s);
        e.tick(10);
        assertArrayEquals(new int[4], e.outputs(0));
    }

    /** Rounding of .5 differs with the sign: accept one unit. */
    private static int[] abs1(int[] v, int want, int at) {
        assertTrue(Math.abs(v[at] - want) <= 1);
        v[at] = want;
        return v;
    }

    @Test public void sliderWithoutSpringKeepsItsValue() {
        Control s = control(Control.Type.SLIDER, 0);
        Engine e = engine();
        e.move(s, 0, 0.6f);
        e.release(s);
        e.tick(0);
        assertEquals(153, e.outputs(0)[0]);
    }

    @Test public void twoButtonsCanShareOneOutput() {
        Control up = control(Control.Type.BUTTON, 1), down = control(Control.Type.BUTTON, 1);
        down.power = -100;
        Engine e = engine();
        e.press(up, true, 0);
        assertEquals(255, e.outputs(0)[1]);
        e.press(down, true, 0);
        assertEquals(0, e.outputs(0)[1]);
        e.press(up, false, 0);
        assertEquals(-255, e.outputs(0)[1]);
    }

    @Test public void tankMixing() {
        Control j = control(Control.Type.JOYSTICK, 0);
        j.tank = true;
        j.b.add(new Target(0, 1));
        Engine e = engine();
        e.move(j, 0, 1);
        assertArrayEquals(new int[]{255, 255, 0, 0}, e.outputs(0));
        e.move(j, 1, 0);
        assertArrayEquals(new int[]{255, -255, 0, 0}, e.outputs(0));
    }

    @Test public void softSliderTakesItsTime() {
        Control s = control(Control.Type.SLIDER, 0);
        s.soft = true;
        Engine e = engine();
        e.tick(1000);
        e.move(s, 0, 1);
        e.tick(2000);
        assertEquals(128, e.outputs(0)[0], 1);
        e.tick(3100);
        assertEquals(255, e.outputs(0)[0]);
        e.stopAll();
        assertEquals("STOP is immediate, even with a soft slider", 0, e.outputs(0)[0]);
    }

    @Test public void sequencePlaysThenReleasesItsOutputs() {
        Sequence q = new Sequence("q");
        Sequence.Step on = new Sequence.Step(Sequence.Kind.SET), wait = new Sequence.Step(Sequence.Kind.WAIT);
        on.port = 3;
        wait.ms = 500;
        q.steps.add(on);
        q.steps.add(new Sequence.Step(Sequence.Kind.SOUND));
        q.steps.add(wait);
        p.sequences.add(q);
        Control b = control(Control.Type.BUTTON, 0);
        b.action = Control.Action.SEQUENCE;
        b.sequence = "q";
        Engine e = engine();
        e.press(b, true, 0);
        assertEquals(255, e.outputs(0)[3]);
        assertEquals("[play whistle]", heard.toString());
        e.tick(499);
        assertTrue(e.isOn(b));
        e.tick(500);
        assertFalse(e.isOn(b));
        assertArrayEquals(new int[4], e.outputs(0));
    }

    @Test(timeout = 2000) public void loopWithoutWaitDoesNotHang() {
        Sequence q = new Sequence("q");
        q.loop = true;
        q.steps.add(new Sequence.Step(Sequence.Kind.SET));
        p.sequences.add(q);
        Engine e = engine();
        e.startSequence("q", 0);
        for (int t = 0; t < 1000; t++) e.tick(t);
        e.stopAll();
        assertArrayEquals(new int[4], e.outputs(0));
    }

    @Test public void lostConnectionPutsItsControlsBackToZero() {
        Control one = control(Control.Type.SLIDER, 0), two = control(Control.Type.SLIDER, 0);
        two.a.get(0).slot = 1;
        Engine e = engine();
        e.move(one, 0, 1);
        e.move(two, 0, 1);
        e.tick(0);
        e.stopSlot(0);
        e.tick(10);
        assertEquals(0, e.outputs(0)[0]);
        assertEquals(255, e.outputs(1)[0]);
    }

    @Test public void profilesSurviveSavingAndSharing() throws JSONException {
        for (String kind : Templates.ALL) {
            Profile t = Templates.make(kind, k -> k);
            t.bricks.set(0, "AA:BB:CC:DD:EE:FF");
            Sequence q = new Sequence("s1");
            q.steps.add(new Sequence.Step(Sequence.Kind.WAIT));
            t.sequences.add(q);
            assertEquals(t.toJson(true).toString(), Profile.fromJson(new JSONObject(t.toJson(true).toString())).toJson(true).toString());
            assertFalse("a shared file must not contain a Bluetooth address", t.toJson(false).toString().contains("AA:BB"));
            for (Control c : t.controls) assertTrue(kind + " " + c.label, t.free(c));
        }
    }

    @Test public void hostileFilesAreContained() throws JSONException {
        JSONObject o = Templates.make("train", k -> k).toJson(true).put("id", "../../evil");
        assertTrue(Profile.fromJson(o).id.matches("[0-9a-f]{8}"));
        assertThrows(JSONException.class, () -> Profile.fromJson(new JSONObject("{\"brickback\":99}")));
        assertThrows(JSONException.class, () -> Profile.fromJson(new JSONObject("{}")));
    }

    @Test public void placeFindsRoomOrSaysNo() {
        int n = 0;
        while (n < 200) {
            Control c = new Control("c" + n, Control.Type.BUTTON);
            c.w = 5; c.h = 3;
            if (!p.place(c)) break;
            assertTrue(p.free(c));
            p.controls.add(c);
            n++;
        }
        assertTrue(n > 15 && n < 200);
    }

    @Test public void protocolBytes() {
        assertArrayEquals(new byte[]{1, 0, 0, (byte) 255, 1, 1, 16, 2, 0, 0, 3, 0, 1}, Protocol.driveAll(new int[]{255, -16, 0, 1}));
        assertArrayEquals(new byte[]{1, 2, 1, 100}, Protocol.drive(2, -100));
        assertArrayEquals(new byte[]{0x0F, 0x08}, Protocol.measure(Protocol.VOLTAGE));
        assertEquals(10, Protocol.login("abc").length);
        assertEquals((byte) 0x90, Protocol.login("abc")[2]); // md5("abc") = 900150983cd24fb0…
        assertEquals(8.2f, Protocol.volts(new byte[]{(byte) (20013 & 0xFF), (byte) (20013 >> 8)}), 0.01f);
        assertEquals(25f, Protocol.celsius(new byte[]{(byte) (21989 & 0xFF), (byte) (21989 >> 8)}), 0.05f);
    }

    @Test public void gamepadDeadZone() {
        assertEquals(0, GamepadInput.clean(0.1f), 0);
        assertEquals(1, GamepadInput.clean(1f), 0);
        assertEquals(-1, GamepadInput.clean(-1f), 0);
        assertTrue(GamepadInput.clean(0.13f) < 0.02f);
    }
}
