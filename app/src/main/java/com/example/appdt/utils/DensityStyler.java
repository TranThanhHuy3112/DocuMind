package com.example.appdt.utils;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import com.example.appdt.model.DisplayDensity;
import com.example.appdt.repository.SettingsRepository;
import com.google.android.material.card.MaterialCardView;

/** Adjusts list card spacing without shrinking text or interactive touch targets. */
public final class DensityStyler {
    private DensityStyler() { }

    public static void applyCard(MaterialCardView card, int compactPaddingDp,
                                 int compactBottomGapDp) {
        applyCard(card, new SettingsRepository(card.getContext()).getDisplayDensity(),
                compactPaddingDp, compactBottomGapDp);
    }

    public static void applyCard(MaterialCardView card, DisplayDensity density,
                                 int compactPaddingDp, int compactBottomGapDp) {
        if (density != DisplayDensity.COMPACT) return;
        Context context = card.getContext();
        ViewGroup.LayoutParams raw = card.getLayoutParams();
        if (raw instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) raw;
            margins.bottomMargin = dp(context, compactBottomGapDp);
            card.setLayoutParams(margins);
        }
        if (card.getChildCount() > 0) {
            View content = card.getChildAt(0);
            int padding = dp(context, compactPaddingDp);
            content.setPadding(padding, padding, padding, padding);
        }
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
