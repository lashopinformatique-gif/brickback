package io.github.brickback;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** One SBrick: try each output to find out what is plugged where, and give it a name. */
public final class BrickActivity extends BaseActivity {
    private Brick brick;
    private TextView title, status;
    private final View[] tests = new View[8];

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        brick = hub.bricks.get(getIntent().getStringExtra("address"));
        if (brick == null) { finish(); return; }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout bar = Ui.row(this);
        TextView back = Ui.button(this, "‹", 0, v -> finish());
        back.setTextSize(28);
        back.setContentDescription(getString(R.string.back));
        bar.addView(back, Ui.lp(this, 56, 56, 0, 0, 0, 0, 0));
        title = Ui.title(this, brick.name, 19);
        bar.addView(title, Ui.lp(this, 0, Ui.WRAP, 1, 0, 0, 8, 0));
        bar.addView(Ui.button(this, getString(R.string.rename), 0, v -> askText(R.string.name, brick.name, n -> {
            brick.name = n;
            title.setText(n);
            hub.saveBricks();
        })), Ui.lp(this, Ui.WRAP, 48, 0, 0, 0, 6, 0));

        bar.addView(helpButton(), Ui.lp(this, 48, 48, 0, 0, 0, 6, 0));

        LinearLayout page = Ui.column(this);
        page.setFocusableInTouchMode(true); // keeps the keyboard closed until a field is tapped
        page.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 20));
        status = Ui.text(this, "", 15, Palette.MUTED);
        status.setLineSpacing(0, 1.2f);
        page.addView(status);
        page.addView(Ui.title(this, getString(R.string.outputs), 18), Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 0, 18, 0, 2));
        page.addView(Ui.text(this, getString(R.string.test_help), 14, Palette.MUTED));
        for (int p = 0; p < 4; p++) page.addView(port(p), Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 0, 10, 0, 0));

        page.addView(Ui.button(this, getString(R.string.password), Palette.CARD, v -> password()), Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 0, 24, 0, 0));
        page.addView(Ui.button(this, getString(R.string.forget_sbrick), Palette.CARD,
                v -> confirm(getString(R.string.forget_question, brick.name), R.string.forget_sbrick, () -> { hub.removeBrick(brick); finish(); })),
                Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 0, 8, 0, 0));
        View scroll = Ui.scroll(this, page);
        scroll.setBackgroundColor(Palette.PLATE);
        setScreen(bar, scroll);
    }

    private View port(int p) {
        LinearLayout c = Ui.column(this);
        c.setBackground(Ui.round(this, Palette.CARD, 10));
        c.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 12));
        c.addView(Ui.title(this, portName(this, null, p), 15));
        LinearLayout r = Ui.row(this);
        android.widget.EditText name = Ui.edit(this, brick.ports[p], s -> { brick.ports[p] = s.trim(); hub.saveBricks(); });
        name.setHint(R.string.port_hint);
        r.addView(name, Ui.lp(this, 0, Ui.WRAP, 1, 0, 0, 8, 0));
        r.addView(tests[p * 2] = hold("◀", R.string.test_back, p, -140), Ui.lp(this, 60, 52, 0, 0, 0, 6, 0));
        r.addView(tests[p * 2 + 1] = hold("▶", R.string.test_forward, p, 140), Ui.lp(this, 60, 52, 0, 0, 0, 0, 0));
        c.addView(r);
        return c;
    }

    /** Runs the output for as long as the button is held. */
    @SuppressLint("ClickableViewAccessibility")
    private View hold(String s, int description, int port, int power) {
        TextView b = Ui.button(this, s, Palette.ACCENT, null);
        b.setContentDescription(getString(description));
        b.setTextSize(24);
        b.setGravity(Gravity.CENTER);
        b.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
                v.setPressed(true);
                hub.testOutput(port, power);
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                v.setPressed(false);
                hub.testOutput(port, 0);
            }
            return true;
        });
        return b;
    }

    private void password() {
        final String[] v = {brick.password};
        LinearLayout box = padded();
        Ui.hint(box, R.string.password_help);
        box.addView(Ui.edit(this, brick.password, s -> v[0] = s));
        dialog(getString(R.string.password)).setView(box).setPositiveButton(R.string.ok, (d, w) -> {
            brick.password = v[0];
            hub.saveBricks();
            Link l = hub.link(brick.address);
            if (l != null) { l.error = 0; l.disconnect(); } // comes back with the new password
        }).setNegativeButton(R.string.cancel, null).show();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (brick != null) hub.testBrick(brick.address);
    }

    @Override
    public void onHubChanged() {
        super.onHubChanged();
        if (status == null) return;
        Link l = hub.link(brick.address);
        boolean ready = l != null && l.state == Link.State.READY;
        for (View v : tests) { v.setEnabled(ready); v.setAlpha(ready ? 1 : 0.35f); }
        status.setText(describe(this, l));
        status.setTextColor(l != null && l.error != 0 ? Palette.WARN : ready ? Palette.OK : Palette.MUTED);
    }

    @SuppressWarnings("deprecation") // getLocales() needs Android 7
    static String volts(BaseActivity a, float v) {
        return String.format(a.getResources().getConfiguration().locale, "%.1f V", v);
    }

    static String describe(BaseActivity a, Link l) {
        if (l != null && l.error != 0) return a.getString(l.error);
        if (l == null || l.state == Link.State.ABSENT) return a.getString(R.string.st_searching);
        if (l.state == Link.State.CONNECTING) return a.getString(R.string.st_connecting);
        StringBuilder s = new StringBuilder(a.getString(R.string.st_connected));
        if (!Float.isNaN(l.volts)) s.append(" · ").append(volts(a, l.volts));
        if (!Float.isNaN(l.celsius)) s.append(" · ").append(Math.round(l.celsius)).append(" °C");
        if (!l.firmware.isEmpty()) s.append("\n").append(a.getString(R.string.firmware, l.firmware));
        return s.toString();
    }
}
