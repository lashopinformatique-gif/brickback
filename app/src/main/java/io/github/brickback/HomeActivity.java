package io.github.brickback;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import io.github.brickback.core.Profile;
import io.github.brickback.core.Templates;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;

/** First screen: the models, and the SBricks. */
public final class HomeActivity extends BaseActivity {
    private static final int REQ_IMPORT = 10, REQ_EXPORT = 11;

    private boolean bricksTab;
    private TextView tabModels, tabBricks;
    private LinearLayout list, actions;
    private Profile exporting;
    private Runnable scanRefresh;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) bricksTab = b.getBoolean("bricks");

        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 6), 0);
        bar.addView(Ui.title(this, getString(R.string.app_name), 21), Ui.lp(this, 0, 56, 1, 0, 0, 0, 0));
        ((TextView) bar.getChildAt(0)).setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(helpButton(), Ui.lp(this, 48, 48, 0, 0, 0, 4, 0));
        TextView more = Ui.button(this, "⋮", 0, this::mainMenu);
        more.setTextSize(22);
        more.setContentDescription(getString(R.string.menu));
        bar.addView(more, Ui.lp(this, 48, 48, 0, 0, 0, 0, 0));

        LinearLayout page = Ui.column(this);
        page.setBackgroundColor(Palette.PLATE);
        LinearLayout tabs = Ui.row(this);
        tabs.setBackgroundColor(Palette.BAR);
        tabModels = Ui.button(this, getString(R.string.models), 0, v -> tab(false));
        tabBricks = Ui.button(this, "SBrick", 0, v -> tab(true));
        tabs.addView(tabModels, Ui.lp(this, 0, 48, 1, 8, 6, 4, 8));
        tabs.addView(tabBricks, Ui.lp(this, 0, 48, 1, 4, 6, 8, 8));
        page.addView(tabs);
        list = Ui.column(this);
        list.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 12));
        page.addView(Ui.scroll(this, list), new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
        actions = Ui.row(this);
        actions.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 12));
        page.addView(actions);
        setScreen(bar, page);
        tab(bricksTab);
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putBoolean("bricks", bricksTab); }

    @Override
    protected void onStart() {
        super.onStart();
        hub.stopBoard();
        hub.testBrick(null);
        hub.want(java.util.Collections.emptyList());
        refresh();
    }

    @Override
    public void onHubChanged() {
        super.onHubChanged();
        if (bricksTab) refresh();
        if (scanRefresh != null) scanRefresh.run();
    }

    private void tab(boolean bricks) {
        bricksTab = bricks;
        tabModels.setBackground(Ui.round(this, bricks ? 0 : Palette.CARD, 8));
        tabBricks.setBackground(Ui.round(this, bricks ? Palette.CARD : 0, 8));
        tabModels.setTextColor(bricks ? Palette.MUTED : Palette.ACCENT);
        tabBricks.setTextColor(bricks ? Palette.ACCENT : Palette.MUTED);
        actions.removeAllViews();
        if (bricks) {
            actions.addView(Ui.button(this, getString(R.string.add_sbrick), Palette.ACCENT, v -> scanDialog()), Ui.lp(this, 0, Ui.WRAP, 1, 0, 0, 0, 0));
        } else {
            actions.addView(Ui.button(this, getString(R.string.import_model), Palette.CARD, v -> importModel()), Ui.lp(this, 0, Ui.WRAP, 1, 0, 0, 4, 0));
            actions.addView(Ui.button(this, getString(R.string.new_model), Palette.ACCENT, v -> newModel()), Ui.lp(this, 0, Ui.WRAP, 2, 4, 0, 0, 0));
        }
        refresh();
    }

    private void refresh() {
        list.removeAllViews();
        if (bricksTab) showBricks(); else showModels();
    }

    private void empty(int title, int body) {
        TextView t = Ui.title(this, getString(title), 18);
        list.addView(t, Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 8, 28, 8, 8));
        TextView s = Ui.text(this, getString(body), 15, Palette.MUTED);
        s.setLineSpacing(0, 1.25f);
        list.addView(s, Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 8, 0, 8, 8));
    }

    private LinearLayout card(int stripe, String title, String sub, int subColor, View.OnClickListener open, View.OnClickListener menu) {
        LinearLayout c = Ui.row(this);
        c.setBackground(Ui.round(this, Palette.CARD, 10));
        View s = new View(this);
        s.setBackground(Ui.round(this, stripe, 3));
        c.addView(s, Ui.lp(this, 6, 40, 0, 12, 0, 0, 0));
        LinearLayout t = Ui.column(this);
        t.addView(Ui.title(this, title, 17));
        t.addView(Ui.text(this, sub, 14, subColor));
        c.addView(t, Ui.lp(this, 0, Ui.WRAP, 1, 14, 12, 4, 12));
        if (menu != null) {
            TextView m = Ui.button(this, "⋮", 0, menu);
            m.setTextSize(20);
            m.setContentDescription(getString(R.string.menu));
            c.addView(m, Ui.lp(this, 48, 48, 0, 0, 0, 4, 0));
        }
        c.setOnClickListener(open);
        list.addView(c, Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 0, 4, 0, 4));
        return c;
    }

    // ---- models ----

    private void showModels() {
        List<Profile> all = hub.store.loadProfiles();
        if (all.isEmpty()) empty(R.string.no_model, hub.bricks.isEmpty() ? R.string.no_model_help : R.string.no_model_help2);
        for (Profile p : all) {
            StringBuilder sub = new StringBuilder();
            for (String a : p.bricks) {
                Brick b = hub.bricks.get(a);
                sub.append(sub.length() == 0 ? "" : ", ").append(b == null ? getString(R.string.no_sbrick_chosen) : b.name);
            }
            int color = p.controls.isEmpty() ? Palette.LINE : Palette.brick(p.controls.get(0).color);
            card(color, p.name, sub.toString(), Palette.MUTED, v -> play(p, false), v -> modelMenu(v, p));
        }
    }

    private void play(Profile p, boolean edit) {
        startActivity(new Intent(this, PlayActivity.class).putExtra("id", p.id).putExtra("edit", edit));
    }

    private void newModel() {
        int[] names = {R.string.t_train, R.string.t_car, R.string.t_tank, R.string.t_crane, R.string.t_sliders, R.string.t_empty};
        String[] items = new String[names.length];
        for (int i = 0; i < items.length; i++) items[i] = getString(names[i]);
        dialog(getString(R.string.new_model)).setItems(items, (d, i) -> {
            Profile p = Templates.make(Templates.ALL[i], k -> word(this, k));
            if (hub.bricks.size() == 1) p.bricks.set(0, hub.bricks.keySet().iterator().next());
            askText(R.string.name, p.name, name -> {
                p.name = name;
                if (hub.store.save(p)) play(p, p.controls.isEmpty()); else toast(R.string.err_save);
            });
        }).setNegativeButton(R.string.cancel, null).show();
    }

    /** Words used by the templates. */
    static String word(Context c, String key) {
        switch (key) {
            case "train": return c.getString(R.string.t_train);
            case "car": return c.getString(R.string.t_car);
            case "tank": return c.getString(R.string.t_tank);
            case "crane": return c.getString(R.string.t_crane);
            case "sliders": return c.getString(R.string.t_sliders);
            case "empty": return c.getString(R.string.new_model);
            case "speed": return c.getString(R.string.w_speed);
            case "lights": return c.getString(R.string.w_lights);
            case "drive": return c.getString(R.string.w_drive);
            case "steer": return c.getString(R.string.w_steer);
            case "turn": return c.getString(R.string.w_turn);
            case "lift": return c.getString(R.string.w_lift);
            case "winch": return c.getString(R.string.w_winch);
            case "output": return c.getString(R.string.w_output);
            case "whistle": return c.getString(R.string.snd_whistle);
            case "rolling": return c.getString(R.string.snd_train);
            case "departure": return c.getString(R.string.snd_departure);
            case "brakes": return c.getString(R.string.snd_brakes);
            default: return c.getString(R.string.snd_horn);
        }
    }

    private void modelMenu(View at, Profile p) {
        PopupMenu m = new PopupMenu(this, at);
        int[] items = {R.string.edit, R.string.rename, R.string.duplicate, R.string.export_file, R.string.share, R.string.delete};
        for (int i : items) m.getMenu().add(0, i, 0, i);
        m.setOnMenuItemClickListener(it -> {
            int i = it.getItemId();
            if (i == R.string.edit) play(p, true);
            else if (i == R.string.rename) askText(R.string.name, p.name, n -> { p.name = n; save(p); });
            else if (i == R.string.duplicate) { p.id = Profile.newId(); p.name = p.name + " 2"; save(p); }
            else if (i == R.string.export_file) export(p);
            else if (i == R.string.share) share(p);
            else confirm(getString(R.string.delete_model, p.name), R.string.delete, () -> { hub.store.delete(p); refresh(); });
            return true;
        });
        m.show();
    }

    private void save(Profile p) {
        if (!hub.store.save(p)) toast(R.string.err_save);
        refresh();
    }

    private static String json(Profile p) throws JSONException { return p.toJson(false).toString(2); }

    private void share(Profile p) {
        try {
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, p.name).putExtra(Intent.EXTRA_TEXT, json(p)), null));
        } catch (JSONException | ActivityNotFoundException e) {
            toast(R.string.err_generic);
        }
    }

    private void export(Profile p) {
        exporting = p;
        String file = p.name.replaceAll("[^\\p{L}\\p{N} _-]", "").trim();
        try {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json").putExtra(Intent.EXTRA_TITLE, (file.isEmpty() ? "model" : file) + ".brickback.json"), REQ_EXPORT);
        } catch (ActivityNotFoundException e) {
            toast(R.string.err_generic);
        }
    }

    private void importModel() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_IMPORT);
        } catch (ActivityNotFoundException e) {
            toast(R.string.err_generic);
        }
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
        if (uri == null) return;
        if (req == REQ_EXPORT && exporting != null) {
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                out.write(json(exporting).getBytes(StandardCharsets.UTF_8));
                toast(R.string.exported);
            } catch (IOException | JSONException | RuntimeException e) {
                toast(R.string.err_save);
            }
        } else if (req == REQ_IMPORT) {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                Profile p = Profile.fromJson(new JSONObject(Store.readText(in)));
                p.id = Profile.newId(); // never replaces an existing model
                if (p.bricks.size() == 1 && hub.bricks.size() == 1) p.bricks.set(0, hub.bricks.keySet().iterator().next());
                save(p);
                toast(R.string.imported);
            } catch (IOException | JSONException | RuntimeException e) {
                toast(R.string.err_import);
            }
        }
    }

    // ---- SBricks ----

    private void showBricks() {
        if (hub.bricks.isEmpty()) empty(R.string.no_sbrick, R.string.no_sbrick_help);
        for (Brick b : hub.bricks.values()) {
            boolean near = hub.inRange(b.address);
            card(near ? Palette.OK : Palette.LINE, b.name, getString(near ? R.string.in_range : R.string.out_of_range),
                    near ? Palette.OK : Palette.MUTED,
                    v -> startActivity(new Intent(this, BrickActivity.class).putExtra("address", b.address)), null);
        }
    }

    private void scanDialog() {
        if (hub.radio() != Hub.Radio.OK) { onHubChanged(); toast(R.string.bt_first); return; }
        LinearLayout box = padded();
        TextView info = Ui.text(this, "", 14, Palette.MUTED);
        LinearLayout found = Ui.column(this);
        CheckBox all = new CheckBox(this);
        all.setText(R.string.show_all);
        box.addView(info);
        box.addView(found);
        box.addView(all);
        AlertDialog d = dialog(getString(R.string.add_sbrick)).setView(Ui.scroll(this, box))
                .setNegativeButton(R.string.close, null).create();
        scanRefresh = () -> {
            found.removeAllViews();
            for (Hub.Seen s : hub.seen.values()) {
                if (hub.bricks.containsKey(s.device.getAddress()) || !s.sbrick && !all.isChecked()) continue;
                String name = s.name == null ? getString(R.string.unnamed) : s.name;
                TextView t = Ui.button(this, name + "\n" + s.device.getAddress(), Palette.CARD, v -> {
                    d.dismiss();
                    hub.addBrick(s);
                    startActivity(new Intent(this, BrickActivity.class).putExtra("address", s.device.getAddress()));
                });
                found.addView(t, Ui.lp(this, Ui.MATCH, 56, 0, 0, 6, 0, 0));
            }
            info.setText(found.getChildCount() == 0 ? R.string.searching : R.string.tap_yours);
        };
        all.setOnCheckedChangeListener((v, on) -> scanRefresh.run());
        d.setOnDismissListener(x -> scanRefresh = null);
        scanRefresh.run();
        d.show();
    }

    // ---- menu ----

    private void mainMenu(View at) {
        PopupMenu m = new PopupMenu(this, at);
        m.getMenu().add(0, R.string.language, 0, R.string.language);
        m.getMenu().add(0, R.string.about, 0, R.string.about);
        m.setOnMenuItemClickListener(it -> {
            if (it.getItemId() == R.string.language) languages();
            else dialog(getString(R.string.app_name) + " " + BuildConfig.VERSION_NAME)
                    .setMessage(R.string.about_text).setPositiveButton(R.string.ok, null).show();
            return true;
        });
        m.show();
    }

    private void languages() {
        String[] names = LANG_NAMES.clone();
        names[0] = getString(R.string.lang_system);
        int now = Math.max(0, java.util.Arrays.asList(LANGS).indexOf(hub.store.prefs.getString("lang", "")));
        dialog(getString(R.string.language)).setSingleChoiceItems(names, now, (d, i) -> {
            hub.store.prefs.edit().putString("lang", LANGS[i]).apply();
            d.dismiss();
            recreate();
        }).setNegativeButton(R.string.cancel, null).show();
    }
}
