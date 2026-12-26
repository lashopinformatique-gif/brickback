package io.github.brickback;

import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The instructions, in the language of the app. */
public final class GuideActivity extends BaseActivity {
    private static final int[][] SECTIONS = {{R.string.g1_t, R.string.g1_b}, {R.string.g2_t, R.string.g2_b},
            {R.string.g3_t, R.string.g3_b}, {R.string.g4_t, R.string.g4_b}, {R.string.g5_t, R.string.g5_b},
            {R.string.g6_t, R.string.g6_b}, {R.string.g7_t, R.string.g7_b}, {R.string.g8_t, R.string.g8_b},
            {R.string.g9_t, R.string.g9_b}, {R.string.g10_t, R.string.g10_b}};
    private static final Pattern NAME = Pattern.compile("\\{(\\w+)\\}");

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout bar = Ui.row(this);
        TextView back = Ui.button(this, "‹", 0, v -> finish());
        back.setTextSize(28);
        back.setContentDescription(getString(R.string.back));
        bar.addView(back, Ui.lp(this, 56, 56, 0, 0, 0, 0, 0));
        bar.addView(Ui.title(this, getString(R.string.help), 19), Ui.lp(this, 0, Ui.WRAP, 1, 0, 0, 8, 0));

        LinearLayout page = Ui.column(this);
        page.setPadding(Ui.dp(this, 20), Ui.dp(this, 4), Ui.dp(this, 20), Ui.dp(this, 32));
        for (int[] s : SECTIONS) {
            page.addView(Ui.title(this, getString(s[0]), 18), Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 0, 20, 0, 4));
            TextView t = Ui.text(this, fill(getString(s[1])), 16, 0xFFD5DADB);
            t.setLineSpacing(0, 1.25f);
            page.addView(t);
        }
        View scroll = Ui.scroll(this, page);
        scroll.setBackgroundColor(Palette.PLATE);
        setScreen(bar, scroll);
    }

    /** Replaces {edit} with the real label of that button, so the guide always matches the screen. */
    private CharSequence fill(String text) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        Matcher m = NAME.matcher(text);
        int from = 0;
        while (m.find()) {
            out.append(text, from, m.start());
            int at = out.length();
            out.append(getString(label(m.group(1))));
            out.setSpan(new StyleSpan(Typeface.BOLD), at, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            out.setSpan(new ForegroundColorSpan(Palette.ACCENT), at, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            from = m.end();
        }
        return out.append(text, from, text.length());
    }

    private static int label(String name) {
        switch (name) {
            case "add": return R.string.add;
            case "add_sbrick": return R.string.add_sbrick;
            case "does_sequence": return R.string.does_sequence;
            case "does_sound": return R.string.does_sound;
            case "edit": return R.string.edit;
            case "export_file": return R.string.export_file;
            case "import_model": return R.string.import_model;
            case "invert": return R.string.invert;
            case "listen": return R.string.listen;
            case "models": return R.string.models;
            case "more": return R.string.more;
            case "my_sound": return R.string.my_sound;
            case "new_model": return R.string.new_model;
            case "ok": return R.string.ok;
            case "password": return R.string.password;
            case "save": return R.string.save;
            case "sequences": return R.string.sequences;
            default: throw new IllegalArgumentException(name);
        }
    }
}
