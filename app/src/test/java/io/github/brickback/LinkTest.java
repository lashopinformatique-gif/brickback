package io.github.brickback;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Looper;
import io.github.brickback.core.Protocol;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.RealObject;
import org.robolectric.shadows.ShadowBluetoothDevice;

/** Talks to a simulated SBrick. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, shadows = {LinkTest.FakeDevice.class, LinkTest.FakeGatt.class})
public class LinkTest {
    static final List<byte[]> written = new ArrayList<>();
    static BluetoothGattCallback cb;
    static BluetoothGatt gatt;
    static boolean refuseGroup, refuseAll, silent;
    static int pending;
    static BluetoothGattService service, info;

    @Implements(BluetoothDevice.class)
    public static class FakeDevice extends ShadowBluetoothDevice {
        @Implementation protected BluetoothGatt connectGatt(Context c, boolean auto, BluetoothGattCallback k, int transport) {
            cb = k;
            gatt = org.robolectric.shadow.api.Shadow.newInstanceOf(BluetoothGatt.class);
            return gatt;
        }
    }

    @Implements(BluetoothGatt.class)
    public static class FakeGatt {
        @RealObject BluetoothGatt real;
        byte[] answer;

        @Implementation protected boolean requestConnectionPriority(int p) { return true; }
        @Implementation protected boolean discoverServices() { cb.onServicesDiscovered(real, 0); return true; }
        @Implementation protected BluetoothGattService getService(java.util.UUID u) { return u.equals(Protocol.SERVICE) ? service : info; }
        @Implementation protected void disconnect() { }
        @Implementation protected void close() { }

        @Implementation protected boolean writeCharacteristic(BluetoothGattCharacteristic c) {
            assertEquals("only one operation at a time", 0, pending);
            byte[] v = c.getValue().clone();
            written.add(v);
            if (silent) return true;
            pending++;
            if (v[0] == 0x0F) answer = v[1] == 8 ? new byte[]{0x2D, 0x4E} : new byte[]{(byte) 0xE5, 0x55};
            int status = refuseAll || refuseGroup && v.length == 13 ? 0x85 : 0;
            new android.os.Handler(Looper.getMainLooper()).postDelayed(() -> { pending--; cb.onCharacteristicWrite(real, c, status); }, 15);
            return true;
        }

        @Implementation protected boolean readCharacteristic(BluetoothGattCharacteristic c) {
            assertEquals("only one operation at a time", 0, pending);
            pending++;
            c.setValue(c.getUuid().equals(Protocol.FIRMWARE) ? "4.20".getBytes() : answer);
            new android.os.Handler(Looper.getMainLooper()).postDelayed(() -> { pending--; cb.onCharacteristicRead(real, c, 0); }, 15);
            return true;
        }
    }

    private Link link;

    @Before public void connect() {
        written.clear();
        refuseGroup = refuseAll = silent = false;
        pending = 0;
        service = new BluetoothGattService(Protocol.SERVICE, 0);
        service.addCharacteristic(new BluetoothGattCharacteristic(Protocol.REMOTE, BluetoothGattCharacteristic.PROPERTY_WRITE, 0));
        info = new BluetoothGattService(Protocol.DEVICE_INFO, 0);
        info.addCharacteristic(new BluetoothGattCharacteristic(Protocol.FIRMWARE, BluetoothGattCharacteristic.PROPERTY_READ, 0));
        link = new Link(new Brick("00:07:80:11:22:33", "Test"), l -> { });
    }

    private void open() {
        link.connect(RuntimeEnvironment.getApplication(), BluetoothAdapter.getDefaultAdapter().getRemoteDevice(link.brick.address));
        cb.onConnectionStateChange(gatt, 0, BluetoothProfile.STATE_CONNECTED);
        run(100);
        assertEquals(Link.State.READY, link.state);
    }

    private void run(int ms) {
        for (int t = 0; t < ms; t += 40) {
            link.tick();
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40));
        }
    }

    private static byte[] lastDrive() {
        for (int i = written.size() - 1; i >= 0; i--) if (written.get(i)[0] == 1) return written.get(i);
        return null;
    }

    @Test public void drivesAndKeepsTheWatchdogFed() {
        open();
        link.setOutputs(new int[]{255, 0, 0, -128});
        assertArrayEquals(Protocol.driveAll(new int[]{255, 0, 0, -128}), lastDrive());
        written.clear();
        run(2000);
        long drives = written.stream().filter(b -> b[0] == 1).count();
        assertTrue("at least one command every 400 ms, got " + drives, drives >= 6);
        assertEquals(0, link.error);
    }

    @Test public void readsBatteryTemperatureAndFirmware() {
        open();
        run(12_000);
        assertEquals(8.2f, link.volts, 0.05f);
        assertEquals(25f, link.celsius, 0.1f);
        assertEquals("4.20", link.firmware);
    }

    @Test public void fallsBackToOnePortAtATime() {
        refuseGroup = true;
        open();
        link.setOutputs(new int[]{10, 20, 30, 40});
        run(600);
        List<byte[]> last = written.subList(written.size() - 8, written.size());
        assertTrue(last.stream().anyMatch(b -> Arrays.equals(b, new byte[]{1, 3, 0, 40})));
        assertEquals(0, link.error);
    }

    @Test public void saysWhenTheSBrickRefuses() {
        refuseAll = true;
        open();
        run(1000);
        assertEquals(R.string.err_refused, link.error);
    }

    @Test public void logsInBeforeDriving() {
        link.brick.password = "secret";
        open();
        assertEquals(5, written.get(0)[0]);
    }

    @Test public void survivesALostAnswer() {
        open();
        silent = true;
        run(300);
        silent = false;
        run(1200);
        link.setOutputs(new int[]{99, 0, 0, 0});
        run(300);
        assertArrayEquals(Protocol.driveAll(new int[]{99, 0, 0, 0}), lastDrive());
    }

    @Test public void disconnectionIsClean() {
        open();
        link.setOutputs(new int[]{255, 0, 0, 0});
        cb.onConnectionStateChange(gatt, 8, BluetoothProfile.STATE_DISCONNECTED);
        run(100);
        assertEquals(Link.State.ABSENT, link.state);
        open();
        run(300);
        assertArrayEquals("nothing restarts by itself", Protocol.driveAll(new int[4]), lastDrive());
    }
}
