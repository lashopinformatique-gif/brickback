package io.github.brickback;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import java.util.List;

/** Small helpers to build screens in code. */
final class Ui {
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    interface IntTo { void set(int v); }
    interface BoolTo { void set(boolean v); }
    interface TextTo { void set(String v); }

    private Ui() { }

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams lp(Context c, int w, int h, float weight, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w > 0 ? dp(c, w) : w, h > 0 ? dp(c, h) : h, weight);
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    static TextView title(Context c, CharSequence s, float sp) {
        TextView t = text(c, s, sp, Palette.TEXT);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static Drawable round(Context c, int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radius));
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), g, null);
    }

    static TextView button(Context c, CharSequence s, int color, View.OnClickListener click) {
        TextView b = title(c, s, 15);
        b.setTextColor(color == 0 ? Palette.TEXT : Palette.on(color));
        b.setGravity(Gravity.CENTER);
        b.setBackground(round(c, color, 8));
        b.setPadding(dp(c, 14), dp(c, 6), dp(c, 14), dp(c, 6));
        b.setMinHeight(dp(c, 48));
        b.setMinWidth(dp(c, 48));
        b.setMaxLines(2);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setFocusable(true);
        b.setOnClickListener(click);
        return b;
    }

    static ScrollView scroll(Context c, View inside) {
        ScrollView s = new ScrollView(c);
        s.addView(inside, new ViewGroup.LayoutParams(MATCH, WRAP));
        return s;
    }

    // ---- form fields ----

    static void caption(LinearLayout box, int label) {
        box.addView(text(box.getContext(), box.getContext().getString(label), 13, Palette.MUTED),
                lp(box.getContext(), MATCH, WRAP, 0, 0, 14, 0, 0));
    }

    static void hint(LinearLayout box, int label) {
        box.addView(text(box.getContext(), box.getContext().getString(label), 13, Palette.MUTED),
                lp(box.getContext(), MATCH, WRAP, 0, 0, 2, 0, 4));
    }

    static EditText edit(Context c, String value, TextTo to) {
        EditText e = new EditText(c);
        e.setText(value);
        e.setSingleLine(true);
        e.setTextSize(16);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int n) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int n) { }
            @Override public void afterTextChanged(Editable s) { to.set(s.toString()); }
        });
        return e;
    }

    static void check(LinearLayout box, int label, boolean value, BoolTo to) {
        CheckBox b = new CheckBox(box.getContext());
        b.setText(label);
        b.setTextSize(15);
        b.setMinHeight(dp(box.getContext(), 44));
        b.setChecked(value);
        b.setOnCheckedChangeListener((v, on) -> to.set(on));
        box.addView(b, lp(box.getContext(), MATCH, WRAP, 0, 0, 2, 0, 0));
    }

    /** The listener only hears choices that differ from the starting one. */
    static Spinner choice(Context c, List<String> items, int selected, IntTo to) {
        Spinner s = new Spinner(c);
        ArrayAdapter<String> a = new ArrayAdapter<>(c, R.layout.item, items);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
        final int first = Math.max(0, Math.min(items.size() - 1, selected));
        s.setSelection(first);
        s.setMinimumHeight(dp(c, 48));
        final int[] last = {first};
        s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int i, long id) {
                if (i != last[0]) { last[0] = i; to.set(i); }
            }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        return s;
    }

    static void percent(LinearLayout box, int label, int value, int min, IntTo to) {
        Context c = box.getContext();
        TextView t = text(c, "", 13, Palette.MUTED);
        box.addView(t, lp(c, MATCH, WRAP, 0, 0, 14, 0, 0));
        SeekBar s = new SeekBar(c);
        s.setMax((100 - min) / 5);
        s.setProgress((value - min) / 5);
        t.setText(c.getString(label, value));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int p, boolean user) {
                int v = min + p * 5;
                t.setText(c.getString(label, v));
                if (user) to.set(v);
            }
            @Override public void onStartTrackingTouch(SeekBar b) { }
            @Override public void onStopTrackingTouch(SeekBar b) { }
        });
        box.addView(s, lp(c, MATCH, 44, 0, 0, 0, 0, 0));
    }
}
