package io.github.brickback;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Locale;

/** Language, Bluetooth warnings and layout shared by every screen. */
abstract class BaseActivity extends Activity implements Hub.Observer {
    /** Languages with a complete translation, each named in its own language. */
    static final String[] LANGS = {"", "en", "fr", "es", "de", "nl", "it", "pt", "pl", "ru", "zh"};
    static final String[] LANG_NAMES = {null, "English", "Français", "Español", "Deutsch", "Nederlands", "Italiano", "Português", "Polski", "Русский", "简体中文"};

    private static final int REQ_PERMISSION = 1;
    private static boolean asked;

    Hub hub;
    private TextView banner;

    @Override
    protected void attachBaseContext(Context base) {
        SharedPreferences p = base.getSharedPreferences("brickback", MODE_PRIVATE);
        String lang = p.getString("lang", "");
        if (!lang.isEmpty()) {
            Configuration c = new Configuration(base.getResources().getConfiguration());
            c.setLocale(new Locale(lang));
            base = base.createConfigurationContext(c);
        }
        super.attachBaseContext(base);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        hub = Hub.get(this);
    }

    /** Puts the Bluetooth warning above the content, and keeps clear of the system bars. */
    void setScreen(View bar, View content) {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Palette.BAR);
        root.setFitsSystemWindows(true);
        root.addView(bar);
        banner = Ui.text(this, "", 14, 0xFF1B1F21);
        banner.setBackgroundColor(Palette.WARN);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setMinHeight(Ui.dp(this, 44));
        banner.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 6));
        banner.setVisibility(View.GONE);
        banner.setOnClickListener(v -> fixRadio(true));
        root.addView(banner, Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 0, 0, 0, 0));
        root.addView(content, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
        setContentView(root);
    }

    @Override
    protected void onStart() {
        super.onStart();
        hub.observe(this);
        hub.screenShown();
    }

    @Override
    protected void onStop() {
        super.onStop();
        hub.forget(this);
        hub.screenHidden();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hub.radio() == Hub.Radio.NEED_PERMISSION && !asked) fixRadio(false);
        else hub.refreshScan(); // Bluetooth or permission may have changed meanwhile
    }

    @Override
    public void onHubChanged() {
        if (banner == null) return;
        int msg = 0;
        switch (hub.radio()) {
            case NO_BLUETOOTH: msg = R.string.bt_none; break;
            case NEED_PERMISSION: msg = R.string.bt_permission; break;
            case OFF: msg = R.string.bt_off; break;
            case NEED_LOCATION: msg = R.string.bt_location; break;
            case SCAN_FAILED: msg = R.string.bt_failed; break;
            default:
        }
        banner.setVisibility(msg == 0 ? View.GONE : View.VISIBLE);
        if (msg != 0) banner.setText(msg);
    }

    private void fixRadio(boolean tapped) {
        switch (hub.radio()) {
            case NEED_PERMISSION:
                if (!asked || shouldShowRequestPermissionRationale(Hub.permissions()[0])) {
                    asked = true;
                    requestPermissions(Hub.permissions(), REQ_PERMISSION);
                } else if (tapped) { // refused for good: only the system settings can undo it
                    open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
                }
                break;
            case OFF:
                open(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
                break;
            case NEED_LOCATION:
                open(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                break;
            default:
                hub.refreshScan();
        }
    }

    private void open(Intent i) {
        try { startActivity(i); } catch (ActivityNotFoundException | SecurityException e) { toast(R.string.err_generic); }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] results) { hub.refreshScan(); }

    /** The question mark that opens the guide. */
    View helpButton() {
        TextView b = Ui.button(this, "?", Palette.CARD, v -> guide());
        b.setTextSize(20);
        b.setContentDescription(getString(R.string.help));
        return b;
    }

    void guide() { startActivity(new Intent(this, GuideActivity.class)); }

    // ---- small dialogs ----

    AlertDialog.Builder dialog(CharSequence title) { return new AlertDialog.Builder(this).setTitle(title); }

    void confirm(CharSequence question, int yes, Runnable then) {
        new AlertDialog.Builder(this).setMessage(question)
                .setPositiveButton(yes, (d, w) -> then.run())
                .setNegativeButton(R.string.cancel, null).show();
    }

    void askText(int title, String value, Ui.TextTo to) {
        final String[] v = {value};
        LinearLayout box = padded();
        View e = Ui.edit(this, value, s -> v[0] = s);
        box.addView(e);
        dialog(getString(title)).setView(box)
                .setPositiveButton(R.string.ok, (d, w) -> { if (!v[0].trim().isEmpty()) to.set(v[0].trim()); })
                .setNegativeButton(R.string.cancel, null).show();
        e.requestFocus();
    }

    LinearLayout padded() {
        LinearLayout box = Ui.column(this);
        box.setFocusableInTouchMode(true); // keeps the keyboard closed until a field is tapped
        box.setPadding(Ui.dp(this, 22), Ui.dp(this, 6), Ui.dp(this, 22), Ui.dp(this, 10));
        return box;
    }

    void toast(int msg) { Toast.makeText(this, msg, Toast.LENGTH_LONG).show(); }

    /** "2 (bottom left) · Motor" */
    static String portName(Context c, Brick b, int port) {
        int[] where = {R.string.port_1, R.string.port_2, R.string.port_3, R.string.port_4};
        String s = c.getString(where[port]);
        return b == null || b.ports[port].isEmpty() ? s : s + " · " + b.ports[port];
    }
}
