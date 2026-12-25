package io.github.brickback.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

/** Bytes exchanged with an SBrick (protocol 17, firmware 4.17 and later). See docs/PROTOCOL.md. */
public final class Protocol {
    private Protocol() { }

    public static final UUID SERVICE = UUID.fromString("4dc591b0-857c-41de-b5f1-15abda665b0c");
    public static final UUID REMOTE = UUID.fromString("02b8cbcc-0e25-4bda-8790-a15f53e6010f");
    public static final UUID DEVICE_INFO = UUID.fromString("0000180a-0000-1000-8000-00805f9b34fb");
    public static final UUID FIRMWARE = UUID.fromString("00002a26-0000-1000-8000-00805f9b34fb");
    /** Bluetooth company identifier found in the advertisements of an SBrick. */
    public static final int COMPANY = 0x0198;

    public static final int VOLTAGE = 0x08, TEMPERATURE = 0x09;

    /** One command for the four ports. */
    public static byte[] driveAll(int[] power) {
        byte[] out = new byte[13];
        out[0] = 0x01;
        for (int p = 0; p < 4; p++) put(out, 1 + p * 3, p, power[p]);
        return out;
    }

    public static byte[] drive(int port, int power) {
        byte[] out = new byte[4];
        out[0] = 0x01;
        put(out, 1, port, power);
        return out;
    }

    private static void put(byte[] out, int at, int port, int power) {
        out[at] = (byte) port;
        out[at + 1] = (byte) (power < 0 ? 1 : 0);
        out[at + 2] = (byte) Math.min(255, Math.abs(power));
    }

    /** Asks for a measurement; the answer is then read on the same characteristic. */
    public static byte[] measure(int channel) { return new byte[]{0x0F, (byte) channel}; }

    public static float volts(byte[] answer) { return u16(answer) * 0.83875f / 2047f; }

    public static float celsius(byte[] answer) { return u16(answer) / 118.85795f - 160f; }

    private static int u16(byte[] b) { return (b[0] & 0xFF) | (b[1] & 0xFF) << 8; }

    /** Logs in as the owner. Only for SBricks on which a password was set. */
    public static byte[] login(String password) {
        try {
            byte[] md5 = MessageDigest.getInstance("MD5").digest(password.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[10];
            out[0] = 0x05;
            System.arraycopy(md5, 0, out, 2, 8);
            return out;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
