package io.github.brickback;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import io.github.brickback.core.Protocol;
import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * Bluetooth connection to one SBrick.
 *
 * An SBrick cuts its outputs when it hears nothing for half a second. The wanted state of the four
 * outputs is therefore sent again several times a second. Android allows a single Bluetooth
 * operation at a time: motors always go first, measurements fill the gaps.
 */
@SuppressLint("MissingPermission") // checked by Hub before any connection
@SuppressWarnings("deprecation")   // the old GATT calls work on every Android version we support
final class Link extends BluetoothGattCallback {
    enum State { ABSENT, CONNECTING, READY }

    interface Listener { void onLink(Link link); }

    private static final long KEEPALIVE_MS = 200, OP_TIMEOUT_MS = 800, CONNECT_TIMEOUT_MS = 12_000, MEASURE_MS = 8_000;

    final Brick brick;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());

    State state = State.ABSENT;
    /** String resource describing the last problem, 0 when all is well. */
    int error;
    float volts = Float.NaN, celsius = Float.NaN;
    String firmware = "";
    long lastAttempt;

    private final int[] wanted = new int[4];
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic remote;

    private enum Op { NONE, DRIVE, LOGIN, MEASURE, READ_MEASURE, FIRMWARE }
    private Op op = Op.NONE;
    private long opSince, lastDrive, lastMeasure;
    private boolean dirty, loginPending, firmwarePending;
    /** This SBrick refuses the four-in-one command: ports are then sent one by one. */
    private boolean oneByOne;
    private final ArrayDeque<byte[]> drives = new ArrayDeque<>();
    private int channel = Protocol.VOLTAGE, measureFailures;

    Link(Brick brick, Listener listener) {
        this.brick = brick;
        this.listener = listener;
    }

    // ---- called from the main thread ----

    void connect(Context ctx, BluetoothDevice device) {
        if (state != State.ABSENT) return;
        lastAttempt = SystemClock.uptimeMillis();
        try {
            gatt = device.connectGatt(ctx.getApplicationContext(), false, this, BluetoothDevice.TRANSPORT_LE);
        } catch (SecurityException e) {
            gatt = null;
        }
        if (gatt != null) set(State.CONNECTING);
    }

    void disconnect() {
        BluetoothGatt g = gatt;
        gatt = null;
        remote = null;
        op = Op.NONE;
        Arrays.fill(wanted, 0);
        if (g != null) {
            try { g.disconnect(); } catch (SecurityException ignored) { }
            close(g);
        }
        if (state != State.ABSENT) set(State.ABSENT);
    }

    void setOutputs(int[] power) {
        if (Arrays.equals(power, wanted)) return;
        System.arraycopy(power, 0, wanted, 0, 4);
        dirty = true;
        pump();
    }

    void tick() {
        long now = SystemClock.uptimeMillis();
        if (state == State.CONNECTING && now - lastAttempt > CONNECT_TIMEOUT_MS) { disconnect(); return; }
        if (state != State.READY) return;
        if (op != Op.NONE && now - opSince > OP_TIMEOUT_MS) op = Op.NONE; // answer lost
        if (now - lastDrive >= KEEPALIVE_MS) dirty = true;
        pump();
    }

    // ---- one operation at a time ----

    private void pump() {
        if (state != State.READY || op != Op.NONE || remote == null || gatt == null) return;
        if (loginPending) {
            loginPending = false;
            write(Protocol.login(brick.password), Op.LOGIN);
            return;
        }
        if (dirty) {
            dirty = false;
            lastDrive = SystemClock.uptimeMillis();
            drives.clear();
            if (oneByOne) for (int p = 0; p < 4; p++) drives.add(Protocol.drive(p, wanted[p]));
            else drives.add(Protocol.driveAll(wanted));
        }
        if (!drives.isEmpty()) { write(drives.poll(), Op.DRIVE); return; }
        if (firmwarePending) {
            firmwarePending = false;
            BluetoothGattService info = gatt.getService(Protocol.DEVICE_INFO);
            BluetoothGattCharacteristic c = info == null ? null : info.getCharacteristic(Protocol.FIRMWARE);
            if (c != null) read(c, Op.FIRMWARE);
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (measureFailures < 3 && now - lastMeasure > MEASURE_MS / 2) {
            lastMeasure = now;
            channel = channel == Protocol.VOLTAGE ? Protocol.TEMPERATURE : Protocol.VOLTAGE;
            write(Protocol.measure(channel), Op.MEASURE);
        }
    }

    private void write(byte[] value, Op what) {
        // With an acknowledgement when possible: that is how an SBrick reports a refusal.
        boolean ack = (remote.getProperties() & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0;
        remote.setWriteType(ack ? BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                : BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE);
        remote.setValue(value);
        try {
            if (gatt.writeCharacteristic(remote)) begin(what);
        } catch (SecurityException ignored) { }
    }

    private void read(BluetoothGattCharacteristic c, Op what) {
        try {
            if (gatt.readCharacteristic(c)) begin(what);
        } catch (SecurityException ignored) { }
    }

    private void begin(Op what) {
        op = what;
        opSince = SystemClock.uptimeMillis();
    }

    // ---- answers, brought back to the main thread ----

    @Override
    public void onConnectionStateChange(final BluetoothGatt g, final int status, final int newState) {
        main.post(() -> {
            if (g != gatt) { if (newState == BluetoothProfile.STATE_DISCONNECTED) close(g); return; }
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                try {
                    g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH);
                    g.discoverServices();
                } catch (SecurityException ignored) { }
            } else {
                disconnect();
            }
        });
    }

    @Override
    public void onServicesDiscovered(final BluetoothGatt g, int status) {
        main.post(() -> {
            if (g != gatt) return;
            BluetoothGattService s = g.getService(Protocol.SERVICE);
            remote = s == null ? null : s.getCharacteristic(Protocol.REMOTE);
            if (remote == null) {
                error = R.string.err_incompatible;
                disconnect();
                return;
            }
            op = Op.NONE;
            oneByOne = false;
            measureFailures = 0;
            lastMeasure = 0;
            loginPending = !brick.password.isEmpty();
            firmwarePending = true;
            dirty = true;
            set(State.READY);
            pump();
        });
    }

    @Override
    public void onCharacteristicWrite(final BluetoothGatt g, BluetoothGattCharacteristic c, final int status) {
        main.post(() -> {
            if (g != gatt) return;
            Op done = op;
            op = Op.NONE;
            boolean ok = status == BluetoothGatt.GATT_SUCCESS;
            if (done == Op.DRIVE) {
                if (!ok && !oneByOne) { oneByOne = true; dirty = true; }
                else setError(ok ? 0 : R.string.err_refused);
            } else if (done == Op.LOGIN) {
                setError(ok ? 0 : R.string.err_password);
            } else if (done == Op.MEASURE) {
                if (ok) { read(remote, Op.READ_MEASURE); return; }
                measureFailures++;
            }
            pump();
        });
    }

    @Override
    public void onCharacteristicRead(final BluetoothGatt g, final BluetoothGattCharacteristic c, final int status) {
        final byte[] v = c.getValue();
        main.post(() -> {
            if (g != gatt) return;
            Op done = op;
            op = Op.NONE;
            boolean ok = status == BluetoothGatt.GATT_SUCCESS && v != null;
            if (done == Op.READ_MEASURE) {
                if (ok && v.length == 2) {
                    if (channel == Protocol.VOLTAGE) volts = Protocol.volts(v); else celsius = Protocol.celsius(v);
                    measureFailures = 0;
                    listener.onLink(this);
                } else {
                    measureFailures++;
                }
            } else if (done == Op.FIRMWARE && ok) {
                firmware = new String(v, java.nio.charset.StandardCharsets.US_ASCII).trim();
                listener.onLink(this);
            }
            pump();
        });
    }

    private void setError(int e) {
        if (e == error) return;
        error = e;
        listener.onLink(this);
    }

    private void set(State s) {
        state = s;
        if (s == State.ABSENT) { volts = Float.NaN; celsius = Float.NaN; }
        listener.onLink(this);
    }

    private static void close(BluetoothGatt g) {
        try { g.close(); } catch (SecurityException ignored) { }
    }
}
