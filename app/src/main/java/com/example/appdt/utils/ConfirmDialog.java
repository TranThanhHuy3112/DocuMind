package com.example.appdt.utils;

import android.content.Context;
import android.widget.Button;

import androidx.appcompat.app.AlertDialog;

import com.example.appdt.R;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** Builds destructive confirmation dialogs with tapjacking protection on the confirm button. */
public final class ConfirmDialog {
    private ConfirmDialog() { }

    public static AlertDialog showDestructive(Context context, int titleRes, String message,
                                              int confirmRes, Runnable onConfirm) {
        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(titleRes)
                .setMessage(message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(confirmRes, (d, which) -> onConfirm.run())
                .create();
        dialog.setOnShowListener(shown -> {
            Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (positive != null) positive.setFilterTouchesWhenObscured(true);
        });
        dialog.show();
        return dialog;
    }
}
