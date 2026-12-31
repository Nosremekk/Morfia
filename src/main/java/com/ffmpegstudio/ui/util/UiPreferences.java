package com.ffmpegstudio.ui.util;

import java.io.File;
import java.util.prefs.Preferences;

/**
 * Lightweight persistence for desktop UI preferences (last opened folder and window geometry).
 * Fails silently in headless, restricted, or CI environments.
 */
public final class UiPreferences {

    private static final String KEY_LAST_DIR = "ui.lastDirectory";
    private static final String KEY_WIN_WIDTH = "ui.window.width";
    private static final String KEY_WIN_HEIGHT = "ui.window.height";
    private static final String KEY_WIN_MAXIMIZED = "ui.window.maximized";

    private UiPreferences() {}

    private static Preferences prefs() {
        try {
            return Preferences.userNodeForPackage(UiPreferences.class);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static File getLastDirectory() {
        Preferences p = prefs();
        if (p == null) return null;
        try {
            String path = p.get(KEY_LAST_DIR, null);
            if (path == null || path.isBlank()) return null;
            File dir = new File(path);
            return (dir.exists() && dir.isDirectory()) ? dir : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void saveLastDirectory(File dir) {
        if (dir == null) return;
        File target = dir.isDirectory() ? dir : dir.getParentFile();
        if (target == null || !target.exists() || !target.isDirectory()) return;
        Preferences p = prefs();
        if (p == null) return;
        try {
            p.put(KEY_LAST_DIR, target.getAbsolutePath());
        } catch (Throwable ignored) {
        }
    }

    public static double getWindowWidth(double def) {
        Preferences p = prefs();
        if (p == null) return def;
        try {
            double val = p.getDouble(KEY_WIN_WIDTH, def);
            return (Double.isFinite(val) && val > 0) ? val : def;
        } catch (Throwable ignored) {
            return def;
        }
    }

    public static double getWindowHeight(double def) {
        Preferences p = prefs();
        if (p == null) return def;
        try {
            double val = p.getDouble(KEY_WIN_HEIGHT, def);
            return (Double.isFinite(val) && val > 0) ? val : def;
        } catch (Throwable ignored) {
            return def;
        }
    }

    public static boolean isWindowMaximized() {
        Preferences p = prefs();
        if (p == null) return false;
        try {
            return p.getBoolean(KEY_WIN_MAXIMIZED, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void saveWindowBounds(double w, double h, boolean maximized) {
        Preferences p = prefs();
        if (p == null) return;
        try {
            if (!maximized && Double.isFinite(w) && w > 0 && Double.isFinite(h) && h > 0) {
                p.putDouble(KEY_WIN_WIDTH, w);
                p.putDouble(KEY_WIN_HEIGHT, h);
            }
            p.putBoolean(KEY_WIN_MAXIMIZED, maximized);
        } catch (Throwable ignored) {
        }
    }
}
