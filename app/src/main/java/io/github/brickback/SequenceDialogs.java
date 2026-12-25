package io.github.brickback;

import android.app.AlertDialog;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.brickback.core.Profile;
import io.github.brickback.core.Sequence;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** List of the sequences of a model, and editor of their steps. */
final class SequenceDialogs {
    private final PlayActivity a;

    SequenceDialogs(PlayActivity a) { this.a = a; }

    void list() { list(() -> { }); }

    void list(Runnable closed) {
        LinearLayout box = a.padded();
        AlertDialog[] d = new AlertDialog[1];
        boolean[] moving = {false};
        Ui.hint(box, R.string.sequence_help);
        for (Sequence s : a.profile.sequences) {
            box.addView(Ui.button(a, s.name, Palette.CARD, v -> { moving[0] = true; d[0].dismiss(); edit(s, closed); }),
                    Ui.lp(a, Ui.MATCH, Ui.WRAP, 0, 0, 6, 0, 0));
        }
        box.addView(Ui.button(a, a.getString(R.string.new_sequence), Palette.ACCENT, v -> {
            Sequence s = new Sequence(Profile.newId());
            s.name = a.getString(R.string.sequence) + " " + (a.profile.sequences.size() + 1);
            a.profile.sequences.add(s);
            moving[0] = true;
            d[0].dismiss();
            edit(s, closed);
        }), Ui.lp(a, Ui.MATCH, Ui.WRAP, 0, 0, 12, 0, 0));
        d[0] = a.dialog(a.getString(R.string.sequences)).setView(Ui.scroll(a, box))
                .setPositiveButton(R.string.close, null)
                .setOnDismissListener(x -> { if (!moving[0]) closed.run(); }).show();
    }

    private void edit(Sequence s, Runnable closed) {
        LinearLayout box = a.padded();
        fill(box, s);
        a.dialog(a.getString(R.string.sequence)).setView(Ui.scroll(a, box))
                .setPositiveButton(R.string.ok, null)
                .setNeutralButton(R.string.delete, (d, w) -> a.profile.sequences.remove(s))
                .setOnDismissListener(d -> list(closed)).show();
    }

    private void fill(LinearLayout box, Sequence s) {
        box.removeAllViews();
        Ui.caption(box, R.string.name);
        box.addView(Ui.edit(a, s.name, v -> s.name = v));
        Ui.check(box, R.string.loop_sequence, s.loop, v -> s.loop = v);
        for (int i = 0; i < s.steps.size(); i++) box.addView(step(box, s, i), Ui.lp(a, Ui.MATCH, Ui.WRAP, 0, 0, 8, 0, 0));
        LinearLayout r = Ui.row(a);
        int[] names = {R.string.step_set, R.string.step_wait, R.string.step_sound};
        for (int k = 0; k < 3; k++) {
            final Sequence.Kind kind = Sequence.Kind.values()[k];
            TextView b = Ui.button(a, "+ " + a.getString(names[k]), Palette.ACCENT, v -> { s.steps.add(new Sequence.Step(kind)); fill(box, s); });
            b.setTextSize(13);
            b.setPadding(Ui.dp(a, 4), 0, Ui.dp(a, 4), 0);
            r.addView(b, Ui.lp(a, 0, 48, 1, k == 0 ? 0 : 6, 0, 0, 0));
        }
        box.addView(r, Ui.lp(a, Ui.MATCH, Ui.WRAP, 0, 0, 14, 0, 0));
        Ui.hint(box, R.string.sequence_end);
    }

    private LinearLayout step(LinearLayout box, Sequence s, int i) {
        Sequence.Step st = s.steps.get(i);
        LinearLayout card = Ui.column(a);
        card.setBackground(Ui.round(a, Palette.CARD, 8));
        card.setPadding(Ui.dp(a, 10), Ui.dp(a, 2), Ui.dp(a, 4), Ui.dp(a, 6));
        LinearLayout head = Ui.row(a);
        int[] names = {R.string.step_set, R.string.step_wait, R.string.step_sound};
        head.addView(Ui.title(a, (i + 1) + ". " + a.getString(names[st.kind.ordinal()]), 14), Ui.lp(a, 0, Ui.WRAP, 1, 0, 0, 0, 0));
        if (i > 0) {
            TextView up = Ui.button(a, "▲", 0, v -> { Collections.swap(s.steps, i, i - 1); fill(box, s); });
            up.setContentDescription(a.getString(R.string.move_up));
            head.addView(up, Ui.lp(a, 48, 48, 0, 0, 0, 0, 0));
        }
        TextView x = Ui.button(a, "✕", 0, v -> { s.steps.remove(i); fill(box, s); });
        x.setContentDescription(a.getString(R.string.delete));
        head.addView(x, Ui.lp(a, 48, 48, 0, 0, 0, 0, 0));
        card.addView(head);
        if (st.kind == Sequence.Kind.SET) {
            card.addView(Ui.choice(a, a.outputNames(), st.slot * 4 + st.port, k -> { st.slot = k / 4; st.port = k % 4; }));
            List<String> p = new ArrayList<>();
            for (int v = 100; v >= -100; v -= 10) p.add(a.getString(R.string.power, v));
            card.addView(Ui.choice(a, p, (100 - st.power) / 10, k -> st.power = 100 - k * 10));
        } else if (st.kind == Sequence.Kind.WAIT) {
            LinearLayout r = Ui.row(a);
            EditText e = Ui.edit(a, String.valueOf(st.ms / 1000f), v -> {
                try {
                    float sec = Float.parseFloat(v.replace(',', '.'));
                    st.ms = Math.round(Math.max(0.05f, Math.min(600, sec)) * 1000);
                } catch (NumberFormatException ignored) { } // while typing
            });
            e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            r.addView(e, Ui.lp(a, 90, Ui.WRAP, 0, 0, 0, 6, 0));
            r.addView(Ui.text(a, a.getString(R.string.seconds), 15, Palette.TEXT));
            card.addView(r);
        } else {
            List<String> ids = a.hub.sounds.all();
            card.addView(Ui.choice(a, a.soundNames(ids), ids.indexOf(st.sound), k -> st.sound = ids.get(k)));
        }
        return card;
    }
}
