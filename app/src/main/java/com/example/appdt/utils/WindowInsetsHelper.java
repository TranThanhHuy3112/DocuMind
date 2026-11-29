package com.example.appdt.utils;

import android.view.View;
import android.view.Window;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

/** Applies system-bar/cutout/IME padding and keeps status/navigation icon contrast consistent. */
public final class WindowInsetsHelper {
    private WindowInsetsHelper() { }

    public static void applySystemBarsAndIme(Window window, View target, boolean darkMode) {
        ViewCompat.setOnApplyWindowInsetsListener(target, (view, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        ViewCompat.requestApplyInsets(target);
        boolean lightIcons = !darkMode;
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, target);
        controller.setAppearanceLightStatusBars(lightIcons);
        controller.setAppearanceLightNavigationBars(lightIcons);
    }
}
