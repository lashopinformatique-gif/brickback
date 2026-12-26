package io.github.brickback;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import io.github.brickback.core.Control;
import io.github.brickback.core.Engine;
import io.github.brickback.core.Profile;
import io.github.brickback.core.Sequence;
import io.github.brickback.core.Templates;
import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;

/** Opens every screen for real, and leaves pictures in app/build/screens. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w411dp-h860dp-xhdpi")
public class ScreensTest {
    private Hub hub;

    @Before public void setUp() {
        ReflectionHelpers.setStaticField(Hub.class, "instance", null);
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Hub.permissions());
        Shadows.shadowOf(android.bluetooth.BluetoothAdapter.getDefaultAdapter()).setEnabled(true);
        hub = Hub.get(RuntimeEnvironment.getApplication());
    }

    /** Pretends the SBrick is connected, for the pictures. */
    private void connected() {
        Link l = hub.link("00:07:80:11:22:33");
        l.state = Link.State.READY;
        l.volts = 8.1f;
        l.celsius = 24;
        l.firmware = "4.20";
        hub.onLink(l);
    }

    private void addBrick() {
        Brick b = new Brick("00:07:80:11:22:33", "Train");
        b.ports[0] = "Moteur";
        b.ports[1] = "Lumières";
        hub.bricks.put(b.address, b);
        hub.saveBricks();
    }

    private void language(String l) { hub.store.prefs.edit().putString("lang", l).commit(); }

    private String word(String k) {
        Context c = RuntimeEnvironment.getApplication();
        android.content.res.Configuration conf = new android.content.res.Configuration(c.getResources().getConfiguration());
        String l = hub.store.prefs.getString("lang", "en");
        conf.setLocale(new java.util.Locale(l));
        return HomeActivity.word(c.createConfigurationContext(conf), k);
    }

    private static void idle() { Shadows.shadowOf(Looper.getMainLooper()).idle(); }

    private static void shoot(View v, String name) throws Exception {
        idle();
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File f = new File("build/screens", name + ".png");
        f.getParentFile().mkdirs();
        try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    private static View root(Activity a) { return a.getWindow().getDecorView(); }

    private static View dialog() {
        Dialog d = ShadowDialog.getLatestDialog();
        assertNotNull(d);
        idle();
        return d.getWindow().getDecorView();
    }

    static View find(View v, String text) {
        if (v instanceof TextView && ((TextView) v).getText().toString().equals(text)) return v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                View f = find(((ViewGroup) v).getChildAt(i), text);
                if (f != null) return f;
            }
        }
        return null;
    }

    private static PadView pad(View v) {
        if (v instanceof PadView) return (PadView) v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                PadView f = pad(((ViewGroup) v).getChildAt(i));
                if (f != null) return f;
            }
        }
        return null;
    }

    private Profile saved(String kind) {
        Profile p = Templates.make(kind, this::word);
        p.bricks.set(0, "00:07:80:11:22:33");
        assertTrue(hub.store.save(p));
        return p;
    }

    private PlayActivity play(Profile p, boolean edit) {
        PlayActivity a = Robolectric.buildActivity(PlayActivity.class, new Intent().putExtra("id", p.id).putExtra("edit", edit)).setup().get();
        idle();
        return a;
    }

    private static void touch(PadView v, int action, float fx, float fy) {
        long t = SystemClock.uptimeMillis();
        v.dispatchTouchEvent(MotionEvent.obtain(t, t, action, v.getWidth() * fx, v.getHeight() * fy, 0));
        idle();
    }

    @Test public void homeInFrench() throws Exception {
        language("fr");
        HomeActivity a = Robolectric.buildActivity(HomeActivity.class).setup().visible().get();
        shoot(root(a), "home-empty");
        addBrick();
        saved("train"); saved("car"); saved("crane");
        a.recreate();
        a = Robolectric.buildActivity(HomeActivity.class).setup().visible().get();
        assertNotNull(find(root(a), "Nouveau modèle"));
        shoot(root(a), "home");
        find(root(a), "SBrick").performClick();
        shoot(root(a), "home-bricks");
        BrickActivity b = Robolectric.buildActivity(BrickActivity.class, new Intent().putExtra("address", "00:07:80:11:22:33")).setup().visible().get();
        connected();
        shoot(root(b), "brick");
    }

    @Test public void trainBoardReactsToFingers() throws Exception {
        language("fr");
        addBrick();
        Profile p = saved("train");
        PlayActivity a = play(p, false);
        PadView v = pad(root(a));
        Engine e = ReflectionHelpers.getField(a, "engine");
        Control speed = a.profile.controls.get(0), lights = a.profile.controls.get(1);
        touch(v, MotionEvent.ACTION_DOWN, 0.2f, 0.25f);
        touch(v, MotionEvent.ACTION_UP, 0.2f, 0.25f);
        touch(v, MotionEvent.ACTION_DOWN, 0.7f, 0.1f);
        touch(v, MotionEvent.ACTION_UP, 0.7f, 0.1f);
        assertTrue("speed " + e.y(speed), e.y(speed) > 0.4f);
        assertTrue(e.isOn(lights));
        assertEquals(255, e.outputs(0)[1]);
        connected();
        shoot(root(a), "play-train");
        find(root(a), "STOP").performClick();
        assertEquals(0, e.y(speed), 0);
        assertEquals(0, e.outputs(0)[1]);
    }

    @Test @Config(qualifiers = "w800dp-h360dp-land-xhdpi") public void landscapeBoards() throws Exception {
        language("fr");
        addBrick();
        for (String k : new String[]{"car", "tank", "crane"}) {
            PlayActivity a = play(saved(k), false);
            connected();
            shoot(root(a), "play-" + k);
        }
        shoot(root(play(saved("car"), true)), "edit-car");
    }

    @Test public void editingMovesAndKeepsControlsApart() throws Exception {
        language("fr");
        addBrick();
        PlayActivity a = play(saved("train"), true);
        PadView v = pad(root(a));
        Control lights = a.profile.controls.get(1);
        int x = lights.x, y = lights.y;
        touch(v, MotionEvent.ACTION_DOWN, 0.6f, 0.08f);
        touch(v, MotionEvent.ACTION_MOVE, 0.6f, 0.3f); // over another control
        touch(v, MotionEvent.ACTION_UP, 0.6f, 0.3f);
        assertEquals(x, lights.x);
        assertEquals(y, lights.y);
        touch(v, MotionEvent.ACTION_DOWN, 0.6f, 0.08f);
        touch(v, MotionEvent.ACTION_UP, 0.6f, 0.08f);
        shoot(dialog(), "dialog-button");
        ShadowDialog.getLatestDialog().dismiss();
        a.onEdit(a.profile.controls.get(0));
        shoot(dialog(), "dialog-slider");
        ShadowDialog.getLatestDialog().dismiss();
        a.onEdit(a.profile.controls.get(2));
        shoot(dialog(), "dialog-sound");
        ShadowDialog.getLatestDialog().dismiss();
        a.slots();
        shoot(dialog(), "dialog-slots");
        ShadowDialog.getLatestDialog().dismiss();
        Sequence s = new Sequence("abc");
        s.name = "Clignotant";
        for (Sequence.Kind k : Sequence.Kind.values()) s.steps.add(new Sequence.Step(k));
        a.profile.sequences.add(s);
        new SequenceDialogs(a).list();
        find(dialog(), "Clignotant").performClick();
        shoot(dialog(), "dialog-sequence");
    }

    @Test public void turningTheBoardKeepsEveryControl() {
        addBrick();
        for (String k : Templates.ALL) {
            PlayActivity a = play(saved(k), true);
            int n = a.profile.controls.size();
            for (int i = 0; i < 2; i++) {
                ReflectionHelpers.callInstanceMethod(a, "turn");
                assertEquals(k, n, a.profile.controls.size());
                for (Control c : a.profile.controls) assertTrue(a.profile.free(c));
            }
        }
    }

    @Test public void everyLanguageOpensEveryScreen() throws Exception {
        addBrick();
        for (String l : BaseActivity.LANGS) {
            if (l.isEmpty()) continue;
            language(l);
            Profile p = saved("train");
            HomeActivity h = Robolectric.buildActivity(HomeActivity.class).setup().visible().get();
            shoot(root(h), "lang-" + l + "-home");
            BrickActivity b = Robolectric.buildActivity(BrickActivity.class, new Intent().putExtra("address", "00:07:80:11:22:33")).setup().visible().get();
            shoot(root(b), "lang-" + l + "-brick");
            find(root(h), "?").performClick();
            assertEquals(GuideActivity.class.getName(), Shadows.shadowOf(h).getNextStartedActivity().getComponent().getClassName());
            GuideActivity g = Robolectric.buildActivity(GuideActivity.class).setup().visible().get();
            shoot(root(g), "lang-" + l + "-guide");
            PlayActivity a = play(p, true);
            List<Control> all = a.profile.controls;
            for (Control c : all) a.onEdit(c);
            shoot(dialog(), "lang-" + l + "-dialog");
            hub.store.delete(p);
        }
    }

    /** The pictures of the README. */
    @Test public void readmePictures() throws Exception {
        for (String l : new String[]{"en", "fr"}) {
            language(l);
            addBrick();
            if (l.equals("en")) { hub.bricks.get("00:07:80:11:22:33").ports[0] = "Motor"; hub.bricks.get("00:07:80:11:22:33").ports[1] = "Lights"; }
            RuntimeEnvironment.setQualifiers("w411dp-h860dp-port-xhdpi");
            PlayActivity a = play(saved("train"), false);
            touch(pad(root(a)), MotionEvent.ACTION_DOWN, 0.2f, 0.25f);
            touch(pad(root(a)), MotionEvent.ACTION_UP, 0.2f, 0.25f);
            connected();
            shoot(root(a), "readme-" + l + "-train");
            BrickActivity b = Robolectric.buildActivity(BrickActivity.class, new Intent().putExtra("address", "00:07:80:11:22:33")).setup().visible().get();
            connected();
            shoot(root(b), "readme-" + l + "-outputs");
            RuntimeEnvironment.setQualifiers("w800dp-h400dp-land-xhdpi");
            a = play(saved("car"), false);
            connected();
            shoot(root(a), "readme-" + l + "-car");
            shoot(root(play(saved("tank"), true)), "readme-" + l + "-edit");
        }
    }

    /** Leaving the app must stop the motors. */
    @Test public void leavingStopsEverything() {
        addBrick();
        org.robolectric.android.controller.ActivityController<PlayActivity> c =
                Robolectric.buildActivity(PlayActivity.class, new Intent().putExtra("id", saved("train").id)).setup();
        Engine e = ReflectionHelpers.getField(c.get(), "engine");
        e.move(c.get().profile.controls.get(0), 0, 1);
        c.pause().stop();
        e.tick(SystemClock.uptimeMillis() + 5000);
        assertEquals(0, e.outputs(0)[0]);
    }
}
