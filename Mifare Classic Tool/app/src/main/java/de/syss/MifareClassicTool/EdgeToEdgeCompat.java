/*
 * Copyright 2026 Gerhard Klostermeier
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */


package de.syss.MifareClassicTool;

import android.app.Activity;
import android.app.Application;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.RoundedCorner;
import android.view.View;
import android.view.ViewParent;
import android.view.WindowInsets;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

/**
 * Keep the classic (non edge-to-edge) look on Android 15+, where
 * edge-to-edge is enforced for apps targeting API 35+ (and the opt-out
 * attribute is ignored from API 36 on).
 * For every Activity, the window's content root gets padded by the same
 * insets the system used to apply itself (system bars, display cutout and
 * the IME if the window resizes for it). The bottom padding is at least the
 * radius of the display's rounded bottom corners, so they don't cut off
 * content. The padded areas are painted in
 * the status and navigation bar colors of the theme. Insets are consumed,
 * so AppCompat lays out its action bar and content like before.
 * Nothing is changed on older Android versions.
 */
public class EdgeToEdgeCompat implements Application.ActivityLifecycleCallbacks {

    /**
     * Register the edge-to-edge workaround for all Activities of the app.
     * Does nothing below Android 15.
     * @param app The application.
     */
    public static void register(Application app) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            app.registerActivityLifecycleCallbacks(new EdgeToEdgeCompat());
        }
    }

    /**
     * Apply the workaround once the Activity has set its content view.
     */
    @Override
    public void onActivityPostCreated(@NonNull Activity activity,
            @Nullable Bundle savedInstanceState) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            apply(activity);
        }
    }

    /**
     * Pad the content root of the Activity's window by the legacy system
     * window insets and paint the padding in the system bar colors.
     * @param activity The Activity to fix.
     */
    @RequiresApi(api = Build.VERSION_CODES.VANILLA_ICE_CREAM)
    @SuppressWarnings("deprecation") // Legacy bar colors and insets on purpose.
    private static void apply(Activity activity) {
        View decor = activity.getWindow().getDecorView();
        View contentRoot = decor.findViewById(android.R.id.content);
        if (contentRoot == null) {
            return;
        }
        // Walk up to the direct child of the decor view. This view holds
        // the whole window content (including the AppCompat action bar).
        ViewParent parent = contentRoot.getParent();
        while (parent != decor) {
            if (!(parent instanceof View)) {
                return;
            }
            contentRoot = (View) parent;
            parent = contentRoot.getParent();
        }

        // Get the bar colors the theme would have used without edge-to-edge.
        // (The attribute array must be sorted by attribute ID.)
        TypedArray a = activity.obtainStyledAttributes(new int[] {
                android.R.attr.statusBarColor,
                android.R.attr.navigationBarColor });
        int statusBarColor = a.getColor(0, Color.BLACK);
        int navBarColor = a.getColor(1, Color.BLACK);
        a.recycle();
        // Don't let the system draw a translucent scrim over the navigation
        // bar color (3-button navigation).
        activity.getWindow().setNavigationBarContrastEnforced(false);

        // Bar backgrounds: top, bottom, left, right.
        final ColorDrawable[] bars = {
                new ColorDrawable(statusBarColor),
                new ColorDrawable(navBarColor),
                new ColorDrawable(navBarColor),
                new ColorDrawable(navBarColor) };
        for (ColorDrawable bar : bars) {
            contentRoot.getOverlay().add(bar);
        }

        contentRoot.setOnApplyWindowInsetsListener((v, insets) -> {
            // The deprecated system window insets are exactly what the
            // system applied before edge-to-edge: system bars, display
            // cutout and (only if the window is in adjustResize mode) the IME.
            Insets legacy = insets.getSystemWindowInsets();
            // Also keep the content above the rounded corners of the display.
            // Otherwise the corners can cut off parts of the buttons that some
            // Activities have at the very bottom.
            int bottom = Math.max(legacy.bottom, Math.max(
                    getRoundedCornerRadius(insets, RoundedCorner.POSITION_BOTTOM_LEFT),
                    getRoundedCornerRadius(insets, RoundedCorner.POSITION_BOTTOM_RIGHT)));
            v.setPadding(legacy.left, legacy.top, legacy.right, bottom);
            updateBarBounds(v, bars);
            return WindowInsets.CONSUMED;
        });
        contentRoot.addOnLayoutChangeListener(
                (v, l, t, r, b, oldL, oldT, oldR, oldB) -> updateBarBounds(v, bars));
        contentRoot.requestApplyInsets();
    }

    /**
     * Get the radius of a rounded corner of the display.
     * @param insets The window insets.
     * @param position The corner, e.g. {@link RoundedCorner#POSITION_BOTTOM_LEFT}.
     * @return The radius in pixels or 0 if there is no rounded corner at this
     * position (or the window does not touch it).
     */
    @RequiresApi(api = Build.VERSION_CODES.S)
    private static int getRoundedCornerRadius(WindowInsets insets, int position) {
        RoundedCorner corner = insets.getRoundedCorner(position);
        return corner == null ? 0 : corner.getRadius();
    }

    /**
     * Fit the bar backgrounds into the padding of the content root.
     * @param v The content root.
     * @param bars Bar backgrounds (top, bottom, left, right).
     */
    private static void updateBarBounds(View v, ColorDrawable[] bars) {
        int w = v.getWidth();
        int h = v.getHeight();
        int top = v.getPaddingTop();
        int bottom = h - v.getPaddingBottom();
        bars[0].setBounds(0, 0, w, top);
        bars[1].setBounds(0, bottom, w, h);
        bars[2].setBounds(0, top, v.getPaddingLeft(), bottom);
        bars[3].setBounds(w - v.getPaddingRight(), top, w, bottom);
    }

    @Override
    public void onActivityCreated(@NonNull Activity activity,
            @Nullable Bundle savedInstanceState) { }

    @Override
    public void onActivityStarted(@NonNull Activity activity) { }

    @Override
    public void onActivityResumed(@NonNull Activity activity) { }

    @Override
    public void onActivityPaused(@NonNull Activity activity) { }

    @Override
    public void onActivityStopped(@NonNull Activity activity) { }

    @Override
    public void onActivitySaveInstanceState(@NonNull Activity activity,
            @NonNull Bundle outState) { }

    @Override
    public void onActivityDestroyed(@NonNull Activity activity) { }
}
