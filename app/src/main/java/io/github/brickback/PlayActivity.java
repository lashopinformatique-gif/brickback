package io.github.brickback;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.hardware.input.InputManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.brickback.core.Control;
import io.github.brickback.core.Engine;
import io.github.brickback.core.Profile;
import io.github.brickback.core.Target;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;

/** The control board of one model, to play with or to change. */
public final class PlayActivity extends BaseActivity implements PadView.Listener, InputManager.InputDeviceListener {
    private static final int REQ_SOUND = 20;

    Profile profile;
    private Engine engine;
    private PadView pad;
    private LinearLayout bar;
    private TextView status;
    private boolean editing;
    private String before;
    private Ui.TextTo soundPicked;
    private final GamepadInput gamepad = new GamepadInput();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        profile = hub.store.loadProfile(getIntent().getStringExtra("id"));
        if (profile == null) { finish(); return; }
        orient();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4));
        pad = new PadView(this, this);
        setScreen(bar, pad);
        // Work in progress survives if Android had to close the screen.
        String draft = b == null ? null : b.getString("draft");
        if (draft != null) {
            try {
                before = profile.toJson(true).toString();
                profile = Profile.fromJson(new JSONObject(draft));
                editing = true;
            } catch (JSONException ignored) { }
        }
        if (editing) edit(false); else if (getIntent().getBooleanExtra("edit", false)) edit(true); else play();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        if (!editing) return;
        try { b.putString("draft", profile.toJson(true).toString()); } catch (JSONException ignored) { }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (profile == null) return;
        getSystemService(InputManager.class).registerInputDeviceListener(this, null);
        hub.testBrick(null);
        if (!editing) run();
        onHubChanged();
    }

    @Override
    protected void onStop() {
        super.onStop();
        getSystemService(InputManager.class).unregisterInputDeviceListener(this);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (engine != null && isFinishing()) hub.stopBoard(engine);
    }

    // ---- play ----

    private void play() {
        editing = false;
        bar.removeAllViews();
        back(this::finish);
        LinearLayout names = Ui.column(this);
        TextView t = Ui.title(this, profile.name, 16);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(t);
        status = Ui.text(this, "", 13, Palette.MUTED);
        status.setMaxLines(2);
        names.addView(status);
        names.setOnClickListener(v -> { if (missing()) slots(); });
        bar.addView(names, Ui.lp(this, 0, Ui.WRAP, 1, 0, 0, 6, 0));
        bar.addView(Ui.button(this, getString(R.string.edit), 0, v -> edit(true)), Ui.lp(this, Ui.WRAP, 48, 0, 0, 0, 6, 0));
        TextView stop = Ui.button(this, "STOP", Palette.STOP, v -> stopAll());
        stop.setTextSize(17);
        bar.addView(stop, Ui.lp(this, 96, 48, 0, 0, 0, 0, 0));
        run();
        if (missing() && !hub.bricks.isEmpty()) slots();
    }

    private void run() {
        engine = hub.start(profile);
        pad.show(profile, engine, false);
        onHubChanged();
    }

    private void stopAll() {
        hub.stopEverything();
        gamepad.reset();
        pad.invalidate();
    }

    private boolean missing() {
        for (String a : profile.bricks) if (!hub.bricks.containsKey(a)) return true;
        return false;
    }

    private void back(Runnable then) {
        TextView b = Ui.button(this, "‹", 0, v -> then.run());
        b.setTextSize(28);
        b.setContentDescription(getString(R.string.back));
        bar.addView(b, Ui.lp(this, 48, 48, 0, 0, 0, 0, 0));
    }

    @Override public void onTouched() { hub.pushOutputs(); }

    @Override
    public void onHubChanged() {
        super.onHubChanged();
        if (editing || status == null) return;
        StringBuilder s = new StringBuilder();
        int color = Palette.OK;
        for (String a : profile.bricks) {
            Brick b = hub.bricks.get(a);
            Link l = hub.link(a);
            if (s.length() > 0) s.append("   ");
            if (b == null) {
                s.append(getString(R.string.tap_to_choose));
                color = Palette.WARN;
                continue;
            }
            if (profile.bricks.size() > 1) s.append(b.name).append(": ");
            if (l != null && l.error != 0) { s.append(getString(l.error)); color = Palette.WARN; }
            else if (l != null && l.state == Link.State.READY) {
                s.append(getString(R.string.st_connected));
                if (!Float.isNaN(l.volts)) s.append(" · ").append(BrickActivity.volts(this, l.volts));
            } else {
                s.append(getString(l != null && l.state == Link.State.CONNECTING ? R.string.st_connecting : R.string.st_searching));
                if (color == Palette.OK) color = Palette.MUTED;
            }
        }
        status.setText(s);
        status.setTextColor(color);
        pad.invalidate(); // a lost connection puts controls back to zero
    }

    // ---- edit ----

    private void edit(boolean fresh) {
        if (fresh) {
            try { before = profile.toJson(true).toString(); } catch (JSONException e) { return; }
        }
        if (engine != null) hub.stopBoard(engine);
        engine = null;
        editing = true;
        status = null;
        bar.removeAllViews();
        back(this::leaveEdit);
        bar.addView(Ui.button(this, getString(R.string.add), Palette.CARD, v -> add()), Ui.lp(this, 0, 48, 1, 0, 0, 6, 0));
        bar.addView(Ui.button(this, getString(R.string.more), Palette.CARD, v -> more()), Ui.lp(this, 0, 48, 1, 0, 0, 6, 0));
        bar.addView(Ui.button(this, getString(R.string.save), Palette.ACCENT, v -> saveEdit()), Ui.lp(this, 0, 48, 1, 0, 0, 0, 0));
        pad.show(profile, null, true);
        if (fresh) toast(R.string.edit_help);
    }

    private void saveEdit() {
        if (!hub.store.save(profile)) { toast(R.string.err_save); return; }
        play();
    }

    private void leaveEdit() {
        try {
            if (profile.toJson(true).toString().equals(before)) { play(); return; }
        } catch (JSONException ignored) { }
        dialog(getString(R.string.unsaved))
                .setPositiveButton(R.string.save, (d, w) -> saveEdit())
                .setNeutralButton(R.string.discard, (d, w) -> {
                    try { profile = Profile.fromJson(new JSONObject(before)); } catch (JSONException ignored) { }
                    orient();
                    play();
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { if (editing) leaveEdit(); else super.onBackPressed(); }

    private void orient() {
        setRequestedOrientation(profile.portrait ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    private void add() {
        String[] items = {getString(R.string.slider), getString(R.string.joystick), getString(R.string.button)};
        dialog(getString(R.string.add)).setItems(items, (d, i) -> {
            Control c = new Control(Profile.newId(), Control.Type.values()[i]);
            c.w = i == 0 ? 5 : i == 1 ? 9 : 5;
            c.h = i == 0 ? 10 : i == 1 ? 9 : 3;
            c.color = profile.controls.size() % Palette.BRICKS.length;
            c.label = items[i];
            c.spring = true;
            if (!profile.place(c)) { toast(R.string.board_full); return; }
            c.a.add(new Target(0, 0));
            if (i == 1) c.b.add(new Target(0, 1));
            profile.controls.add(c);
            pad.invalidate();
            onEdit(c);
        }).show();
    }

    private void more() {
        String[] items = {getString(R.string.sbricks_of_model), getString(R.string.sequences),
                getString(profile.portrait ? R.string.to_landscape : R.string.to_portrait), getString(R.string.help)};
        dialog(profile.name).setItems(items, (d, i) -> {
            if (i == 0) slots();
            else if (i == 1) new SequenceDialogs(this).list();
            else if (i == 2) turn();
            else guide();
        }).show();
    }

    /** Changes the orientation of the board and puts every control back where it fits. */
    private void turn() {
        try {
            Profile p = Profile.fromJson(profile.toJson(true));
            List<Control> all = new ArrayList<>(p.controls);
            p.portrait = !p.portrait;
            p.controls.clear();
            for (Control c : all) {
                if (!p.place(c)) { toast(R.string.board_full); return; } // never drop a control silently
                p.controls.add(c);
            }
            profile = p;
        } catch (JSONException e) {
            return;
        }
        orient();
        pad.show(profile, null, true);
    }

    @Override public void onEdit(Control c) { new ControlDialog(this, c).show(); }

    void changed() { pad.invalidate(); }

    void remove(Control c) {
        profile.controls.remove(c);
        pad.invalidate();
    }

    /** Which SBrick plays which role in this model. */
    void slots() {
        LinearLayout box = padded();
        AlertDialog[] d = new AlertDialog[1];
        Ui.hint(box, hub.bricks.isEmpty() ? R.string.no_sbrick_help : R.string.slots_help);
        List<Brick> known = new ArrayList<>(hub.bricks.values());
        List<String> names = new ArrayList<>();
        names.add(getString(R.string.none));
        for (Brick b : known) names.add(b.name);
        for (int i = 0; i < profile.bricks.size(); i++) {
            final int slot = i;
            box.addView(Ui.text(this, getString(R.string.slot, i + 1), 13, Palette.MUTED), Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 0, 10, 0, 0));
            box.addView(Ui.choice(this, names, known.indexOf(hub.bricks.get(profile.bricks.get(i))) + 1,
                    k -> profile.bricks.set(slot, k == 0 ? "" : known.get(k - 1).address)));
        }
        if (editing && profile.bricks.size() < Profile.MAX_SLOTS) {
            box.addView(Ui.button(this, getString(R.string.add_slot), Palette.CARD, v -> {
                profile.bricks.add("");
                d[0].dismiss();
                slots();
            }), Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 0, 12, 0, 0));
        }
        d[0] = dialog(getString(R.string.sbricks_of_model)).setView(Ui.scroll(this, box))
                .setPositiveButton(R.string.ok, (x, w) -> {
                    if (editing) return;
                    if (!hub.store.save(profile)) toast(R.string.err_save);
                    run();
                }).show();
    }

    // ---- choices offered by the dialogs ----

    List<String> outputNames() {
        List<String> out = new ArrayList<>();
        for (int s = 0; s < profile.bricks.size(); s++) {
            Brick b = hub.bricks.get(profile.bricks.get(s));
            for (int p = 0; p < 4; p++) {
                String n = portName(this, b, p);
                out.add(profile.bricks.size() == 1 ? n : (b == null ? getString(R.string.slot, s + 1) : b.name) + " · " + n);
            }
        }
        return out;
    }

    List<String> soundNames(List<String> ids) {
        List<String> out = new ArrayList<>();
        for (String id : ids) out.add(Sounds.name(this, id));
        return out;
    }

    void pickSound(Ui.TextTo then) {
        soundPicked = then;
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), REQ_SOUND);
        } catch (android.content.ActivityNotFoundException e) {
            toast(R.string.err_generic);
        }
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
        if (req != REQ_SOUND || uri == null || soundPicked == null) return;
        try {
            soundPicked.set(hub.sounds.add(uri));
        } catch (IOException | RuntimeException e) {
            toast(R.string.err_import);
        }
    }

    // ---- gamepad ----

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (engine != null && !editing && GamepadInput.isPad(e.getSource()) && key(e.getKeyCode(), e.getAction() == KeyEvent.ACTION_DOWN, e.getRepeatCount())) return true;
        return super.dispatchKeyEvent(e);
    }

    private boolean key(int code, boolean down, int repeat) {
        boolean used = false;
        for (Control c : profile.controls) {
            if (c.type != Control.Type.BUTTON || c.padKey == 0 || c.padKey != code) continue;
            used = true;
            if (repeat == 0) engine.press(c, down, SystemClock.uptimeMillis());
        }
        if (used) { onTouched(); pad.invalidate(); }
        return used;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (engine == null || editing || !e.isFromSource(InputDevice.SOURCE_JOYSTICK) || e.getActionMasked() != MotionEvent.ACTION_MOVE) {
            return super.dispatchGenericMotionEvent(e);
        }
        gamepad.read(e, (code, down) -> key(code, down, 0));
        for (Control c : profile.controls) {
            if (c.type == Control.Type.SLIDER) {
                if (gamepad.moved(c.padAxis)) engine.move(c, 0, gamepad.value(c.padAxis));
            } else if (c.type == Control.Type.JOYSTICK && !c.padAxis.isEmpty()) {
                String x = c.padAxis + "X", y = c.padAxis + "Y";
                if (gamepad.moved(x) || gamepad.moved(y)) engine.move(c, gamepad.value(x), gamepad.value(y));
            }
        }
        gamepad.done();
        onTouched();
        pad.invalidate();
        return true;
    }

    @Override public void onInputDeviceAdded(int id) { }
    @Override public void onInputDeviceChanged(int id) { }

    /** A gamepad that switches off must not leave a motor running. */
    @Override
    public void onInputDeviceRemoved(int id) {
        if (engine == null || !gamepad.lost(id)) return;
        stopAll();
        toast(R.string.gamepad_lost);
    }
}
