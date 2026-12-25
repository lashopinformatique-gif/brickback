package io.github.brickback;

import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import android.view.KeyEvent;
import android.view.View;
import android.widget.CheckBox;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.brickback.core.Control;
import io.github.brickback.core.Sequence;
import io.github.brickback.core.Target;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Settings of one control. */
final class ControlDialog {
    private final PlayActivity a;
    private final Control c;
    private final LinearLayout box;

    ControlDialog(PlayActivity a, Control c) {
        this.a = a;
        this.c = c;
        box = a.padded();
    }

    void show() {
        fill();
        int title = c.type == Control.Type.SLIDER ? R.string.slider : c.type == Control.Type.JOYSTICK ? R.string.joystick : R.string.button;
        a.dialog(a.getString(title)).setView(Ui.scroll(a, box))
                .setPositiveButton(R.string.ok, null)
                .setNeutralButton(R.string.delete, (d, w) -> a.remove(c))
                .setOnDismissListener(d -> a.changed()).show();
    }

    private void fill() {
        box.removeAllViews();
        Ui.caption(box, R.string.label);
        box.addView(Ui.edit(a, c.label, s -> c.label = s));
        colors();
        switch (c.type) {
            case SLIDER:
                targets(R.string.outputs, c.a);
                Ui.check(box, R.string.spring, c.spring, v -> c.spring = v);
                Ui.check(box, R.string.forward_only, c.forwardOnly, v -> c.forwardOnly = v);
                Ui.check(box, R.string.soft, c.soft, v -> c.soft = v);
                axis(GamepadInput.SLIDER_AXES, new int[]{R.string.none, R.string.axis_lx, R.string.axis_ly, R.string.axis_rx, R.string.axis_ry, R.string.axis_triggers});
                break;
            case JOYSTICK:
                Ui.check(box, R.string.tank, c.tank, v -> { c.tank = v; fill(); });
                targets(c.tank ? R.string.left_track : R.string.left_right, c.a);
                targets(c.tank ? R.string.right_track : R.string.up_down, c.b);
                axis(GamepadInput.STICKS, new int[]{R.string.none, R.string.stick_l, R.string.stick_r});
                break;
            default:
                button();
        }
    }

    private void colors() {
        LinearLayout r = Ui.row(a);
        for (int i = 0; i < Palette.BRICKS.length; i++) {
            final int k = i;
            View v = new View(a);
            GradientDrawable g = new GradientDrawable();
            g.setColor(Palette.BRICKS[i]);
            g.setCornerRadius(Ui.dp(a, 6));
            if (i == c.color % Palette.BRICKS.length) g.setStroke(Ui.dp(a, 3), 0xFFFFFFFF);
            v.setBackground(g);
            v.setContentDescription(a.getString(Palette.NAMES[i]));
            v.setOnClickListener(x -> { c.color = k; fill(); });
            r.addView(v, Ui.lp(a, 40, 40, 0, 0, 0, 8, 0));
        }
        HorizontalScrollView s = new HorizontalScrollView(a);
        s.setHorizontalScrollBarEnabled(false);
        s.addView(r);
        box.addView(s, Ui.lp(a, Ui.MATCH, Ui.WRAP, 0, 0, 10, 0, 0));
    }

    private void targets(int caption, List<Target> list) {
        Ui.caption(box, caption);
        List<String> names = a.outputNames();
        for (Target t : list) {
            box.addView(Ui.choice(a, names, t.slot * 4 + t.port, i -> { t.slot = i / 4; t.port = i % 4; }));
            LinearLayout r = Ui.row(a);
            CheckBox inv = new CheckBox(a);
            inv.setText(R.string.invert);
            inv.setChecked(t.invert);
            inv.setOnCheckedChangeListener((v, on) -> t.invert = on);
            r.addView(inv, Ui.lp(a, 0, Ui.WRAP, 1, 0, 0, 0, 0));
            List<String> max = new ArrayList<>();
            for (int m = 100; m >= 10; m -= 10) max.add(a.getString(R.string.max, m));
            r.addView(Ui.choice(a, max, (100 - t.max) / 10, i -> t.max = 100 - i * 10), Ui.lp(a, 0, Ui.WRAP, 1, 0, 0, 0, 0));
            TextView x = Ui.button(a, "✕", 0, v -> { list.remove(t); fill(); });
            x.setContentDescription(a.getString(R.string.delete));
            r.addView(x, Ui.lp(a, 48, 48, 0, 0, 0, 0, 0));
            box.addView(r);
        }
        box.addView(Ui.button(a, a.getString(R.string.add_output), Palette.CARD, v -> {
            list.add(new Target(0, Math.min(3, list.size())));
            fill();
        }), Ui.lp(a, Ui.MATCH, Ui.WRAP, 0, 0, 4, 0, 0));
    }

    private void button() {
        Ui.caption(box, R.string.does);
        box.addView(Ui.choice(a, Arrays.asList(a.getString(R.string.does_output), a.getString(R.string.does_sound), a.getString(R.string.does_sequence)),
                c.action.ordinal(), i -> { c.action = Control.Action.values()[i]; fill(); }));
        if (c.action == Control.Action.OUTPUT) {
            targets(R.string.outputs, c.a);
            Ui.percent(box, R.string.power, c.power, -100, v -> c.power = v);
            Ui.check(box, R.string.toggle, c.toggle, v -> c.toggle = v);
        } else if (c.action == Control.Action.SOUND) {
            Ui.caption(box, R.string.sound);
            List<String> ids = a.hub.sounds.all();
            box.addView(Ui.choice(a, a.soundNames(ids), ids.indexOf(c.sound), i -> c.sound = ids.get(i)));
            Ui.check(box, R.string.loop_sound, c.loop, v -> c.loop = v);
            LinearLayout r = Ui.row(a);
            r.addView(Ui.button(a, a.getString(R.string.listen), Palette.CARD, v -> a.hub.sounds.play("preview", c.sound, false)), Ui.lp(a, 0, Ui.WRAP, 1, 0, 0, 6, 0));
            r.addView(Ui.button(a, a.getString(R.string.my_sound), Palette.CARD, v -> a.pickSound(id -> { c.sound = id; fill(); })), Ui.lp(a, 0, Ui.WRAP, 1, 0, 0, 0, 0));
            box.addView(r, Ui.lp(a, Ui.MATCH, Ui.WRAP, 0, 0, 8, 0, 0));
        } else {
            Ui.caption(box, R.string.sequence);
            List<Sequence> all = a.profile.sequences;
            if (all.isEmpty()) {
                Ui.hint(box, R.string.no_sequence);
            } else {
                List<String> names = new ArrayList<>();
                int now = -1;
                for (int i = 0; i < all.size(); i++) {
                    names.add(all.get(i).name);
                    if (all.get(i).id.equals(c.sequence)) now = i;
                }
                if (now < 0) { now = 0; c.sequence = all.get(0).id; }
                box.addView(Ui.choice(a, names, now, i -> c.sequence = all.get(i).id));
            }
            box.addView(Ui.button(a, a.getString(R.string.sequences), Palette.CARD, v -> new SequenceDialogs(a).list(this::fill)), Ui.lp(a, Ui.MATCH, Ui.WRAP, 0, 0, 6, 0, 0));
        }
        Ui.caption(box, R.string.pad_button);
        String key = c.padKey == 0 ? a.getString(R.string.none) : KeyEvent.keyCodeToString(c.padKey).replace("KEYCODE_", "").replace("BUTTON_", "").replace('_', ' ');
        box.addView(Ui.button(a, key, Palette.CARD, v -> capture()), Ui.lp(a, Ui.MATCH, Ui.WRAP, 0, 0, 4, 0, 0));
    }

    /** Waits for a press on the gamepad. */
    private void capture() {
        AlertDialog d = a.dialog(a.getString(R.string.pad_button)).setMessage(R.string.press_pad)
                .setNegativeButton(R.string.cancel, null)
                .setNeutralButton(R.string.none, (x, w) -> { c.padKey = 0; fill(); }).create();
        d.setOnKeyListener((x, code, e) -> {
            if (!GamepadInput.isPad(e.getSource()) || e.getAction() != KeyEvent.ACTION_DOWN) return false;
            c.padKey = code;
            d.dismiss();
            fill();
            return true;
        });
        d.show();
    }

    private void axis(String[] ids, int[] names) {
        Ui.caption(box, R.string.pad_axis);
        List<String> n = new ArrayList<>();
        for (int i : names) n.add(a.getString(i));
        box.addView(Ui.choice(a, n, Arrays.asList(ids).indexOf(c.padAxis), i -> c.padAxis = ids[i]));
    }
}
