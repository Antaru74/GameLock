package com.gamelock.helper;

import android.content.ContentResolver;
import android.content.Context;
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

    private static void log(String s) { System.out.println(s); }

    // Ambil system context lewat refleksi (ActivityThread = hidden API)
    private static ContentResolver resolver() throws Exception {
        if (cr == null) {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            if (thread == null) thread = at.getMethod("systemMain").invoke(null);
            Context ctx = (Context) at.getMethod("getSystemContext").invoke(thread);
            cr = ctx.getContentResolver();
        }
        return cr;
    }

    private static Object svc() throws Exception {
        if (svc == null) {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder b = (IBinder) sm.getMethod("getService", String.class).invoke(null, "statusbar");
            Class<?> stub = Class.forName("com.android.internal.statusbar.IStatusBarService$Stub");
            svc = stub.getMethod("asInterface", IBinder.class).invoke(null, b);
        }
        return svc;
    }

    // Gestur: key asli crDroid 17
    private static void crGesture(boolean on) {
        try {
            Settings.Secure.putInt(resolver(), "ax_gaming_gesture_lock", on ? 1 : 0);
            log("OK ax_gaming_gesture_lock=" + (on ? 1 : 0));
        } catch (Throwable t) { log("ERR ax_gaming " + t); }
    }

    // Status bar: immersive mode universal
    private static void immersive(boolean on) {
        try {
            Settings.Global.putString(resolver(), "policy_control",
                on ? "immersive.full=*" : "null");
            log("OK immersive=" + on);
        } catch (Throwable t) { log("ERR immersive " + t); }
    }

    // Fallback legacy (di-ignore kalau ROM tidak dukung)
    private static void legacyDisable(int what, IBinder token) {
        try {
            Class.forName("com.android.internal.statusbar.IStatusBarService")
                .getMethod("disable", int.class, IBinder.class, String.class)
                .invoke(svc(), what, token, "com.gamelock");
        } catch (Throwable ignored) {}
    }

    private static void gesture(boolean on) {
        crGesture(on);
        legacyDisable(on ? GESTURE_FLAGS : 0, TOKEN_G);
    }
    private static void status(boolean on) {
        immersive(on);
        legacyDisable(on ? DISABLE_EXPAND : 0, TOKEN_S);
    }
    private static void unlockAll() { gesture(false); status(false); }

    public static void main(String[] args) {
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
