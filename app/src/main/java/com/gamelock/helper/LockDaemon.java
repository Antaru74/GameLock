package com.gamelock.helper;

import android.os.Binder;
import android.os.IBinder;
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

    private static Object svc() throws Exception {
        if (svc == null) {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder b = (IBinder) sm.getMethod("getService", String.class).invoke(null, "statusbar");
            Class<?> stub = Class.forName("com.android.internal.statusbar.IStatusBarService$Stub");
            svc = stub.getMethod("asInterface", IBinder.class).invoke(null, b);
        }
        return svc;
    }

    private static void disableFlags(int what, IBinder token) {
        try {
            Class.forName("com.android.internal.statusbar.IStatusBarService")
                .getMethod("disable", int.class, IBinder.class, String.class)
                .invoke(svc(), what, token, "com.gamelock");
            System.out.println("OK disable " + what);
        } catch (Throwable t) { System.out.println("ERR disable " + t); }
    }

    private static void gesture(boolean on) {
        disableFlags(on ? GESTURE_FLAGS : 0, TOKEN_G);   // universal (jalan di ROM-mu)
        try {                                            // best-effort utk ROM baru
            Class.forName("com.android.internal.statusbar.IStatusBarService")
                .getMethod("setBlockedGesturalNavigation", boolean.class).invoke(svc(), on);
        } catch (Throwable ignored) {}
    }
    private static void status(boolean on) {
        disableFlags(on ? DISABLE_EXPAND : 0, TOKEN_S);
    }
    private static void unlockAll() { gesture(false); status(false); }

    public static void main(String[] args) {
        System.out.println("READY");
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
                    case "ping": System.out.println("pong"); break;
                    case "exit": unlockAll(); System.exit(0);
                }
            }
        } catch (Exception ignored) {}
        unlockAll();
    }
}
