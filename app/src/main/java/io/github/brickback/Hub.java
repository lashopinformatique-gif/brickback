package io.github.brickback;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import io.github.brickback.core.Engine;
import io.github.brickback.core.Profile;
import io.github.brickback.core.Protocol;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Shared by all screens: known SBricks, their connections, the running board and the sounds. */
@SuppressLint("MissingPermission")
final class Hub implements Link.Listener {
    enum Radio { OK, NO_BLUETOOTH, NEED_PERMISSION, OFF, NEED_LOCATION, SCAN_FAILED }

    interface Observer { void onHubChanged(); }

    static final class Seen {
        BluetoothDevice device;
        String name;
        boolean sbrick;
        int rssi;
        long at;
    }

    private static final long TICK_MS = 40, RESCAN_MS = 60_000, RETRY_MS = 3_000, FAR_AFTER_MS = 15_000;

    private static Hub instance;

    static Hub get(Context c) {
        if (instance == null) instance = new Hub(c.getApplicationContext());
        return instance;
    }

    final Store store;
    final Sounds sounds;
    final Map<String, Brick> bricks;
    final Map<String, Seen> seen = new LinkedHashMap<>();

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, Link> links = new HashMap<>();
    private final Set<Observer> observers = new HashSet<>();
    private Set<String> wanted = new HashSet<>();

    private Profile profile;
    private Engine engine;
    /** Output test, used when no board is running. */
    private String testAddress;
    private final int[] test = new int[4];

    private BluetoothLeScanner scanner;
    private boolean scanFailed;
    private long scanSince;
    private int visible;

    private Hub(Context ctx) {
        this.ctx = ctx;
        store = new Store(ctx);
        sounds = new Sounds(ctx);
        bricks = store.loadBricks();
    }

    // ---- screens ----

    void observe(Observer o) { observers.add(o); }
    void forget(Observer o) { observers.remove(o); }
    private void changed() { for (Observer o : observers.toArray(new Observer[0])) o.onHubChanged(); }

    void screenShown() {
        if (visible++ == 0) main.post(ticker);
        refreshScan();
    }

    /** Leaving the app stops every motor and frees the SBricks for another phone. */
    void screenHidden() {
        if (--visible > 0) return;
        stopEverything();
        main.removeCallbacks(ticker);
        stopScan();
        for (Link l : links.values()) l.disconnect();
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            pushOutputs();
            for (Link l : links.values().toArray(new Link[0])) l.tick();
            if (scanner != null && SystemClock.uptimeMillis() - scanSince > RESCAN_MS) refreshScan();
            main.postDelayed(this, TICK_MS);
        }
    };

    // ---- running board ----

    Engine start(Profile p) {
        stopBoard();
        profile = p;
        engine = new Engine(p, sounds);
        want(p.bricks);
        return engine;
    }

    void stopBoard() {
        if (engine != null) engine.stopAll();
        pushOutputs();
        engine = null;
        profile = null;
        sounds.stopAll();
    }

    /** Only if this board is still the running one: another screen may have taken over. */
    void stopBoard(Engine mine) { if (engine == mine) stopBoard(); }

    void stopEverything() {
        if (engine != null) engine.stopAll();
        Arrays.fill(test, 0);
        sounds.stopAll();
        pushOutputs();
    }

    /** Applies what is touched right away, without waiting for the next tick. */
    void pushOutputs() {
        if (engine != null) {
            engine.tick(SystemClock.uptimeMillis());
            for (Link l : links.values()) l.setOutputs(sum(l.brick.address));
        } else {
            for (Link l : links.values()) {
                l.setOutputs(l.brick.address.equals(testAddress) ? test : new int[4]);
            }
        }
    }

    private int[] sum(String address) {
        int[] out = new int[4];
        for (int s = 0; s < profile.bricks.size(); s++) {
            if (!profile.bricks.get(s).equals(address)) continue;
            int[] v = engine.outputs(s);
            for (int i = 0; i < 4; i++) out[i] = Math.max(-255, Math.min(255, out[i] + v[i]));
        }
        return out;
    }

    void testBrick(String address) {
        testAddress = address;
        Arrays.fill(test, 0);
        if (address != null) want(Arrays.asList(address));
    }

    void testOutput(int port, int power) {
        test[port] = power;
        pushOutputs();
    }

    // ---- SBricks ----

    Link link(String address) { return links.get(address); }

    void addBrick(Seen s) {
        String address = s.device.getAddress();
        String name = s.name == null || s.name.trim().isEmpty() ? "SBrick" : s.name.trim();
        String unique = name;
        for (int n = 2; nameTaken(unique); n++) unique = name + " " + n;
        bricks.put(address, new Brick(address, unique));
        saveBricks();
        changed();
    }

    private boolean nameTaken(String name) {
        for (Brick b : bricks.values()) if (b.name.equals(name)) return true;
        return false;
    }

    void removeBrick(Brick b) {
        bricks.remove(b.address);
        Link l = links.remove(b.address);
        if (l != null) l.disconnect();
        saveBricks();
        changed();
    }

    void saveBricks() { store.saveBricks(bricks.values()); }

    /** Connects to these SBricks, and only these. */
    void want(Collection<String> addresses) {
        wanted = new HashSet<>();
        for (String a : addresses) if (bricks.containsKey(a)) wanted.add(a);
        for (Link l : links.values().toArray(new Link[0])) {
            if (!wanted.contains(l.brick.address)) { l.disconnect(); links.remove(l.brick.address); }
        }
        for (String a : wanted) if (!links.containsKey(a)) links.put(a, new Link(bricks.get(a), this));
        long now = SystemClock.uptimeMillis();
        for (Seen s : seen.values()) if (now - s.at < FAR_AFTER_MS) tryConnect(s);
        changed();
    }

    boolean inRange(String address) {
        Link l = links.get(address);
        if (l != null && l.state == Link.State.READY) return true;
        Seen s = seen.get(address);
        return s != null && SystemClock.uptimeMillis() - s.at < FAR_AFTER_MS;
    }

    private void tryConnect(Seen s) {
        Link l = links.get(s.device.getAddress());
        if (l == null || l.state != Link.State.ABSENT || visible == 0) return;
        if (l.lastAttempt == 0 || SystemClock.uptimeMillis() - l.lastAttempt > RETRY_MS) l.connect(ctx, s.device);
    }

    @Override
    public void onLink(Link l) {
        if (l.state == Link.State.ABSENT && engine != null) {
            for (int s = 0; s < profile.bricks.size(); s++) {
                if (profile.bricks.get(s).equals(l.brick.address)) engine.stopSlot(s);
            }
        }
        changed();
    }

    // ---- Bluetooth ----

    static String[] permissions() {
        if (Build.VERSION.SDK_INT >= 31) {
            return new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT};
        }
        return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    private BluetoothAdapter adapter() {
        BluetoothManager m = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
        return m == null ? null : m.getAdapter();
    }

    Radio radio() {
        BluetoothAdapter a = adapter();
        if (a == null) return Radio.NO_BLUETOOTH;
        for (String p : permissions()) {
            if (ctx.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return Radio.NEED_PERMISSION;
        }
        if (!a.isEnabled()) return Radio.OFF;
        if (Build.VERSION.SDK_INT >= 28 && Build.VERSION.SDK_INT < 31) {
            LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
            if (lm != null && !lm.isLocationEnabled()) return Radio.NEED_LOCATION;
        }
        return scanFailed ? Radio.SCAN_FAILED : Radio.OK;
    }

    /** Starts the search again. Android slows down a search that lasts too long. */
    void refreshScan() {
        stopScan();
        scanFailed = false;
        if (visible > 0 && radio() == Radio.OK) {
            scanner = adapter().getBluetoothLeScanner();
            if (scanner != null) {
                try {
                    scanner.startScan(null, new ScanSettings.Builder()
                            .setScanMode(ScanSettings.SCAN_MODE_BALANCED).build(), callback);
                    scanSince = SystemClock.uptimeMillis();
                } catch (RuntimeException e) { // permission withdrawn, or Bluetooth switched off meanwhile
                    scanner = null;
                    scanFailed = true;
                }
            }
        }
        changed();
    }

    private void stopScan() {
        BluetoothLeScanner s = scanner;
        scanner = null;
        if (s == null) return;
        try { s.stopScan(callback); } catch (RuntimeException ignored) { }
    }

    private final ScanCallback callback = new ScanCallback() {
        @Override public void onScanResult(int type, ScanResult r) {
            BluetoothDevice d = r.getDevice();
            ScanRecord rec = r.getScanRecord();
            String name = rec == null ? null : rec.getDeviceName();
            boolean sbrick = rec != null && rec.getManufacturerSpecificData(Protocol.COMPANY) != null
                    || name != null && name.toLowerCase(Locale.ROOT).contains("sbrick");
            long now = SystemClock.uptimeMillis();
            Seen s = seen.get(d.getAddress());
            boolean news = s == null || sbrick && !s.sbrick || now - s.at > FAR_AFTER_MS;
            if (s == null) { s = new Seen(); seen.put(d.getAddress(), s); }
            s.device = d;
            if (name != null) s.name = name;
            s.sbrick |= sbrick;
            s.rssi = r.getRssi();
            s.at = now;
            tryConnect(s);
            if (news) changed();
        }

        @Override public void onScanFailed(int code) {
            scanner = null;
            scanFailed = true;
            changed();
        }
    };
}
