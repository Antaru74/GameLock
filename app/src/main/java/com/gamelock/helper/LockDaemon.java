package com.gamelock.helper;

import android.content.ContentResolver;
import android.os.Binder;
import android.os.IBinder;
import android.provider.Settings;
import java.io.BufferedReader;
import java.io.InputStreamReader;

public class LockDaemon {
    private static final int DISABLE_EXPAND = 0x00010000;
    private static final int DISABLE_HOME   = 0x00200000;
    private static final int DISABLE_BACK   = 0x00400000;
    private static final int DISABLE_RECENT = 0x02000000;
    private static final int GESTURE_FLAGS = DISABLE_HOME | DISABLE_BACK | DISABLE_RECENT;

    private static final IBinder TOKEN_G = new Binder();
    private static final IBinder TOKEN_S = new Binder();
    private static Object svc;
    private static ContentResolver cr;

    private static Object svc() throws Exception {
        if (svc == null) {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder b = (IBinder) sm.getMethod("getService", String.class).invoke(null, "statusbar");
            Class<?> stub = Class.forName("com.android.internal.statusbar.IStatusBarService$Stub");
            svc = stub.getMethod("asInterface", IBinder.class).invoke(null, b);
        }
        return svc;
    }

    private static void log(String s) { System.out.println(s); }

    // ---------- crDroid 17 specific ----------
    private static void crDroidGesture(boolean on) {
        try {
            Settings.Secure.putInt(cr, "ax_gaming_gesture_lock", on ? 1 : 0);
            log("OK crDroidGesture " + on);
        } catch (Throwable t) { log("ERR crDroidGesture " + t); }
    }

    private static void crDroidStatus(boolean on) {
        try {
            // beberapa ROM crDroid juga punya setting ini
            Settings.Secure.putInt(cr, "ax_gaming_statusbar_lock", on ? 1 : 0);
            log("OK crDroidStatus " + on);
        } catch (Throwable t) { log("ERR crDroidStatus " + t); }
    }

    // ---------- Immersive per-app (universal Android 12+) ----------
    private static void immersive(String pkg, boolean on) {
        try {
            String cur = Settings.Global.getString(cr, "policy_control");
            String tag = "immersive.full=" + pkg;
            String next;
            if (on) {
                next = (cur == null || cur.isEmpty()) ? tag : cur + "," + tag;
            } else {
                if (cur == null) { log("immersive already off"); return; }
                next = cur.replace("," + tag, "").replace(tag + ",", "")
                          .replace(tag, "").replaceAll("^,|,$", "");
            }
            Settings.Global.putString(cr, "policy_control", next.isEmpty() ? "null" : next);
            log("OK immersive " + on + " -> " + next);
        } catch (Throwable t) { log("ERR immersive " + t); }
    }

    // ---------- Fallback legacy (Android <17 atau ROM lama) ----------
    private static void legacyDisable(int what, IBinder token) {
        try {
            Class.forName("com.android.internal.statusbar.IStatusBarService")
                .getMethod("disable", int.class, IBinder.class, String.class)
                .invoke(svc(), what, token, "com.gamelock");
        } catch (Throwable ignored) {}
    }
    private static void legacyGesture(boolean on) {
        try {
            Class.forName("com.android.internal.statusbar.IStatusBarService")
                .getMethod("setBlockedGesturalNavigation", boolean.class).invoke(svc(), on);
        } catch (Throwable ignored) {}
    }

    // ---------- Orchestration ----------
    private static void gesture(boolean on) {
        crDroidGesture(on);
        legacyDisable(on ? GESTURE_FLAGS : 0, TOKEN_G);
        legacyGesture(on);
    }

    private static void status(boolean on) {
        crDroidStatus(on);
        immersive("*", on);
        legacyDisable(on ? DISABLE_EXPAND : 0, TOKEN_S);
    }

    private static void unlockAll() {
        gesture(false); status(false);
    }

    public static void main(String[] args) {
        try {
            cr = android.app.ActivityThread.currentActivityThread()
                    .getSystemContext().getContentResolver();
        } catch (Throwable t) {
            log("FATAL cannot get ContentResolver: " + t);
            System.exit(1);
        }
        log("READY");
        Runtime.getRuntime().addShutdownHook(new Thread(LockDaemon::unlockAll));
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(System.in));
            String line;
            while ((line = r.readLine()) != null) {
                switch (line.trim()) {
                    case "g1": gesture(true); break;
                    case "g0": gesture(false); break;
                    case "s1": status(true); break;
                    case "s0": status(false); break;
                    case "a1": gesture(true); status(true); break;
                    case "a0": unlockAll(); break;
                    case "exit": unlockAll(); System.exit(0);
                    case "ping": log("pong"); break;
                }
            }
        } catch (Exception ignored) {}
        unlockAll();
    }
}
