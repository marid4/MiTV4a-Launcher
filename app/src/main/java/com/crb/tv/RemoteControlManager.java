package com.crb.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.ConsumerIrManager;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Pengelola Remote ADB (TCP/IP Port 5555) & Infra Red (ConsumerIrManager 38kHz NEC)
 * untuk Crb Launcher (com.crb.tv).
 */
public final class RemoteControlManager {

    private static final String PREFS_NAME = "crb_launcher_prefs";
    private static final String KEY_ADB_HOST = "pref_remote_adb_host";
    private static final String KEY_ADB_PORT = "pref_remote_adb_port";
    private static final String KEY_IR_BRAND = "pref_remote_ir_brand";

    // Kode Tombol Standar Remote
    public static final int BTN_POWER = 0;
    public static final int BTN_MUTE = 1;
    public static final int BTN_VOL_UP = 2;
    public static final int BTN_VOL_DOWN = 3;
    public static final int BTN_CH_UP = 4;
    public static final int BTN_CH_DOWN = 5;
    public static final int BTN_UP = 6;
    public static final int BTN_DOWN = 7;
    public static final int BTN_LEFT = 8;
    public static final int BTN_RIGHT = 9;
    public static final int BTN_OK = 10;
    public static final int BTN_BACK = 11;
    public static final int BTN_HOME = 12;
    public static final int BTN_MENU = 13;
    public static final int BTN_INPUT = 14;
    public static final int BTN_PLAY_PAUSE = 15;

    public static final String[] IR_BRAND_NAMES = new String[]{
            "Xiaomi Mi TV / Android TV",
            "Samsung TV",
            "LG TV",
            "Polytron / Sharp TV",
            "Sony TV",
            "Set-Top Box (DVB-T2)"
    };

    // Alamat NEC 8-bit per merek
    private static final int[] IR_BRAND_ADDRESSES = new int[]{
            0x04, // Xiaomi / Generic NEC
            0x07, // Samsung
            0x04, // LG
            0x10, // Polytron / Sharp
            0x01, // Sony
            0x00  // STB DVB-T2
    };

    // Perintah NEC per tombol (BTN_POWER .. BTN_PLAY_PAUSE)
    private static final int[] IR_NEC_COMMANDS = new int[]{
            0x08, // POWER
            0x09, // MUTE
            0x02, // VOL+
            0x03, // VOL-
            0x00, // CH+
            0x01, // CH-
            0x40, // UP
            0x41, // DOWN
            0x07, // LEFT
            0x06, // RIGHT
            0x44, // OK
            0x28, // BACK
            0x7C, // HOME
            0x43, // MENU
            0x0B, // INPUT
            0xB0  // PLAY/PAUSE
    };

    // Android KeyEvent codes untuk ADB shell input keyevent
    public static int mapButtonToAndroidKeyCode(int btn) {
        switch (btn) {
            case BTN_POWER: return 26;
            case BTN_MUTE: return 164;
            case BTN_VOL_UP: return 24;
            case BTN_VOL_DOWN: return 25;
            case BTN_CH_UP: return 166;
            case BTN_CH_DOWN: return 167;
            case BTN_UP: return 19;
            case BTN_DOWN: return 20;
            case BTN_LEFT: return 21;
            case BTN_RIGHT: return 22;
            case BTN_OK: return 23;
            case BTN_BACK: return 4;
            case BTN_HOME: return 3;
            case BTN_MENU: return 82;
            case BTN_INPUT: return 178;
            case BTN_PLAY_PAUSE: return 85;
            default: return 23;
        }
    }

    public static String getSavedAdbHost(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return p.getString(KEY_ADB_HOST, "127.0.0.1");
    }

    public static int getSavedAdbPort(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return p.getInt(KEY_ADB_PORT, 5555);
    }

    public static void saveAdbTarget(Context ctx, String host, int port) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        p.edit().putString(KEY_ADB_HOST, host).putInt(KEY_ADB_PORT, port).apply();
    }

    public static int getSavedIrBrandIndex(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int idx = p.getInt(KEY_IR_BRAND, 0);
        if (idx < 0 || idx >= IR_BRAND_NAMES.length) idx = 0;
        return idx;
    }

    public static void saveIrBrandIndex(Context ctx, int idx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        p.edit().putInt(KEY_IR_BRAND, idx).apply();
    }

    // =========================================================================
    // 1. REMOTE ADB OVER WI-FI (TCP/IP)
    // =========================================================================

    public static String testAdbConnectionSync(String host, int port) {
        long start = System.currentTimeMillis();
        Socket socket = null;
        try {
            socket = new Socket();
            socket.connect(new InetSocketAddress(host, port), 2500);
            socket.setSoTimeout(2500);
            long ms = System.currentTimeMillis() - start;
            return "TERHUBUNG ke " + host + ":" + port + " (" + ms + " ms)";
        } catch (Exception e) {
            return "GAGAL ke " + host + ":" + port + " (" + e.getMessage() + ")";
        } finally {
            try {
                if (socket != null) socket.close();
            } catch (Exception ignored) {
            }
        }
    }

    public static String sendAdbKeyEventSync(String host, int port, int androidKeyCode) {
        // Jika target adalah localhost, coba eksekusi langsung juga bila diizinkan sistem
        if ("127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host)) {
            try {
                Process proc = Runtime.getRuntime().exec(new String[]{"input", "keyevent", String.valueOf(androidKeyCode)});
                int code = proc.waitFor();
                if (code == 0) {
                    return "ADB Lokal OK: keyevent " + androidKeyCode;
                }
            } catch (Exception ignored) {
            }
        }

        Socket socket = null;
        try {
            socket = new Socket();
            socket.connect(new InetSocketAddress(host, port), 2500);
            socket.setSoTimeout(2500);
            OutputStream out = socket.getOutputStream();
            InputStream in = socket.getInputStream();

            // 1. Kirim ADB CNXN packet
            byte[] banner = "host::features=shell_v2,cmd".getBytes(StandardCharsets.US_ASCII);
            writeAdbPacket(out, 0x4E584E43, 0x01000000, 4096, banner); // "CNXN"

            int[] respHdr = readAdbHeader(in);
            if (respHdr == null) {
                return "ADB: Tidak ada respon dari " + host + ":" + port;
            }
            if (respHdr[0] == 0x48545541) { // "AUTH"
                return "ADB butuh otorisasi USB/RSA di TV target (" + host + ":" + port + ")";
            }
            if (respHdr[0] != 0x4E584E43) { // bukan "CNXN"
                return "ADB ditolak oleh target (" + host + ":" + port + ")";
            }

            // 2. Kirim ADB OPEN shell:input keyevent <code >
            String cmd = "shell:input keyevent " + androidKeyCode + "\0";
            byte[] cmdBytes = cmd.getBytes(StandardCharsets.US_ASCII);
            writeAdbPacket(out, 0x4E45504F, 1, 0, cmdBytes); // "OPEN"

            // Baca ACK singkat (OKAY / WRTE)
            readAdbHeader(in);
            return "ADB Terkirim (" + host + ":" + port + "): keyevent " + androidKeyCode;
        } catch (Exception e) {
            return "ADB Gagal (" + host + ":" + port + "): Pastikan ADB Wi-Fi aktif";
        } finally {
            try {
                if (socket != null) socket.close();
            } catch (Exception ignored) {
            }
        }
    }

    private static void writeAdbPacket(OutputStream out, int command, int arg0, int arg1, byte[] payload) throws Exception {
        int len = payload != null ? payload.length : 0;
        int crc = 0;
        if (payload != null) {
            for (byte b : payload) {
                crc += (b & 0xFF);
            }
        }
        ByteBuffer buf = ByteBuffer.allocate(24 + len).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(command);
        buf.putInt(arg0);
        buf.putInt(arg1);
        buf.putInt(len);
        buf.putInt(crc);
        buf.putInt(command ^ 0xFFFFFFFF);
        if (payload != null && len > 0) {
            buf.put(payload);
        }
        out.write(buf.array());
        out.flush();
    }

    private static int[] readAdbHeader(InputStream in) throws Exception {
        byte[] hdr = new byte[24];
        int read = 0;
        while (read < 24) {
            int r = in.read(hdr, read, 24 - read);
            if (r < 0) return null;
            read += r;
        }
        ByteBuffer bb = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN);
        int cmd = bb.getInt();
        int arg0 = bb.getInt();
        int arg1 = bb.getInt();
        int dataLen = bb.getInt();
        bb.getInt(); // crc
        bb.getInt(); // magic
        if (dataLen > 0 && dataLen < 65536) {
            byte[] skip = new byte[dataLen];
            int s = 0;
            while (s < dataLen) {
                int r = in.read(skip, s, dataLen - s);
                if (r < 0) break;
                s += r;
            }
        }
        return new int[]{cmd, arg0, arg1};
    }

    // =========================================================================
    // 2. INFRA RED (ConsumerIrManager - 38kHz NEC)
    // =========================================================================

    public static boolean hasIrEmitter(Context ctx) {
        try {
            ConsumerIrManager ir = (ConsumerIrManager) ctx.getSystemService(Context.CONSUMER_IR_SERVICE);
            return ir != null && ir.hasIrEmitter();
        } catch (Exception e) {
            return false;
        }
    }

    public static String transmitIrButton(Context ctx, int brandIndex, int buttonCode) {
        try {
            ConsumerIrManager ir = (ConsumerIrManager) ctx.getSystemService(Context.CONSUMER_IR_SERVICE);
            if (ir == null || !ir.hasIrEmitter()) {
                return "Sensor Infra Red (IR Blaster) tidak tersedia di perangkat ini.";
            }
            int safeBrand = (brandIndex >= 0 && brandIndex < IR_BRAND_ADDRESSES.length) ? brandIndex : 0;
            int safeBtn = (buttonCode >= 0 && buttonCode < IR_NEC_COMMANDS.length) ? buttonCode : BTN_OK;

            int address = IR_BRAND_ADDRESSES[safeBrand];
            int command = IR_NEC_COMMANDS[safeBtn];
            int[] necPattern = buildNecPattern(address, command);

            ir.transmit(38000, necPattern);
            return "IR Terkirim (" + IR_BRAND_NAMES[safeBrand] + "): Kode 0x"
                    + Integer.toHexString(command).toUpperCase();
        } catch (Exception e) {
            return "Gagal kirim IR: " + e.getMessage();
        }
    }

    /**
     * Menghasilkan pola pulsa mikrodetik standar NEC 38kHz:
     * Header 9000us ON + 4500us OFF + 32 bit (addr, ~addr, cmd, ~cmd) + Stop 562us ON.
     */
    private static int[] buildNecPattern(int address, int command) {
        int[] pattern = new int[2 + (32 * 2) + 1];
        int idx = 0;
        pattern[idx++] = 9000;
        pattern[idx++] = 4500;

        int invAddr = (~address) & 0xFF;
        int invCmd = (~command) & 0xFF;
        long frame = ((long) (address & 0xFF))
                | (((long) invAddr) << 8)
                | (((long) (command & 0xFF)) << 16)
                | (((long) invCmd) << 24);

        for (int bit = 0; bit < 32; bit++) {
            pattern[idx++] = 562;
            boolean one = ((frame >> bit) & 1L) == 1L;
            pattern[idx++] = one ? 1687 : 562;
        }
        pattern[idx] = 562;
        return pattern;
    }
}
