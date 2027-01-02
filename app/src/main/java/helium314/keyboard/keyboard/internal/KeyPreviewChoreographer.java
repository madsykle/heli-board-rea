/*
 * Copyright (C) 2014 The Android Open Source Project
 * modified
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */

package helium314.keyboard.keyboard.internal;

import android.animation.ValueAnimator;
import android.content.Context;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;

import helium314.keyboard.keyboard.Key;
import helium314.keyboard.latin.BuildConfig;
import helium314.keyboard.latin.LabsPreview;
import helium314.keyboard.latin.PreviewEntrance;
import helium314.keyboard.latin.common.ColorType;
import helium314.keyboard.latin.common.Colors;
import helium314.keyboard.latin.common.CoordinateUtils;
import helium314.keyboard.latin.settings.Settings;
import helium314.keyboard.latin.utils.ViewLayoutUtils;

import java.util.ArrayDeque;
import java.util.HashMap;

/**
 * This class controls pop up key previews. This class decides:
 * - what kind of key previews should be shown.
 * - where key previews should be placed.
 * - how key previews should be shown and dismissed.
 */
public final class KeyPreviewChoreographer {
    private static final class DarkPreview {
        static final android.view.animation.DecelerateInterpolator EASE_OUT =
                new android.view.animation.DecelerateInterpolator(1.5f);
    }

    // Free {@link KeyPreviewView} pool that can be used for key preview.
    private final ArrayDeque<KeyPreviewView> mFreeKeyPreviewViews = new ArrayDeque<>();
    private final PreviewRelease mRelease = "labs".equals(BuildConfig.BUILD_TYPE)
            ? new PreviewRelease(mFreeKeyPreviewViews) : null;

    public void cancelRelease() {
        if (mRelease != null) mRelease.cancel();
    }

    // Map from {@link Key} to {@link KeyPreviewView} that is currently being displayed as key
    // preview.
    private final HashMap<Key,KeyPreviewView> mShowingKeyPreviewViews = new HashMap<>();

    public void clearRefinedPreviews(final boolean detached) {
        if (mRelease != null) mRelease.clear(mShowingKeyPreviewViews, detached);
    }

    private final KeyPreviewDrawParams mParams;

    public KeyPreviewChoreographer(final KeyPreviewDrawParams params) {
        mParams = params;
    }

    private KeyPreviewView obtainKeyPreviewView(final ViewGroup placerView) {
        KeyPreviewView keyPreviewView = mFreeKeyPreviewViews.poll();
        if (keyPreviewView != null) {
            return keyPreviewView;
        }
        final Context context = placerView.getContext();
        keyPreviewView = new KeyPreviewView(context, null /* attrs */);
        keyPreviewView.setBackgroundResource(mParams.mPreviewBackgroundResId);
        placerView.addView(keyPreviewView, ViewLayoutUtils.newLayoutParam(placerView, 0, 0));
        return keyPreviewView;
    }

    public boolean isShowingKeyPreview(final Key key) {
        return mShowingKeyPreviewViews.containsKey(key);
    }

    public void dismissKeyPreview(final Key key) {
        dismissKeyPreview(key, false);
    }

    public void dismissKeyPreview(final Key key, final boolean animate) {
        if (key == null) {
            return;
        }
        final KeyPreviewView keyPreviewView = mShowingKeyPreviewViews.get(key);
        if (keyPreviewView == null) {
            return;
        }
        // Dismiss preview
        mShowingKeyPreviewViews.remove(key);
        if ("labs".equals(BuildConfig.BUILD_TYPE)) keyPreviewView.finishFirstDraw(false);
        keyPreviewView.setTag(null);
        if (animate && mRelease != null && mRelease.start(keyPreviewView)) return;
        keyPreviewView.setVisibility(View.INVISIBLE);
        if (keyPreviewView.getScaleX() != 1f || keyPreviewView.getScaleY() != 1f) {
            keyPreviewView.animate().cancel();
            keyPreviewView.setScaleX(1f);
            keyPreviewView.setScaleY(1f);
        }
        if ("labs".equals(BuildConfig.BUILD_TYPE)) keyPreviewView.markReused();
        mFreeKeyPreviewViews.add(keyPreviewView);
    }

    public void placeAndShowKeyPreview(final Key key, final KeyboardIconsSet iconsSet,
            final KeyDrawParams drawParams, final int fullKeyboardViewWidth, final int[] keyboardOrigin,
            final ViewGroup placerView, final long downTime) {
        final boolean refined = "labs".equals(BuildConfig.BUILD_TYPE)
                && Settings.getValues().mColors.getRefinedDark();
        final boolean timing = "labs".equals(BuildConfig.BUILD_TYPE) && LabsPreview.INSTANCE.active();
        final long start = timing ? System.nanoTime() : 0;
        // Retain the active entrance and its first-draw sample across a same-key refresh.
        final KeyPreviewView existing = refined ? mShowingKeyPreviewViews.get(key)
                : mShowingKeyPreviewViews.remove(key);
        final boolean visible = refined && existing != null;
        final KeyPreviewView keyPreviewView = existing != null ? existing : obtainKeyPreviewView(placerView);
        if (timing && !visible) keyPreviewView.beginFirstDraw(start, downTime);
        placeKeyPreview(key, keyPreviewView, iconsSet, drawParams, fullKeyboardViewWidth, keyboardOrigin,
                timing && LabsPreview.INSTANCE.single());
        showKeyPreview(key, keyPreviewView, refined, visible);
        if (timing && !visible) LabsPreview.INSTANCE.setup(keyPreviewView.wasReused(), System.nanoTime() - start);
    }

    private void placeKeyPreview(Key key, KeyPreviewView keyPreviewView, KeyboardIconsSet iconsSet,
            KeyDrawParams drawParams, int fullKeyboardViewWidth, int[] originCoords,
            boolean singleMeasure) {
        keyPreviewView.setPreviewVisual(key, iconsSet, drawParams);
        final Colors colors = Settings.getValues().mColors;
        final boolean bubbleAboveKey = colors.getPreviewBubbleAboveKey();
        if (bubbleAboveKey) {
            // REA fork: this theme's preview is a bubble that stops at the top edge of the key. Its
            // bounds always reach the bottom of the key (see previewY below), so the part below the
            // top edge is the tail to leave unpainted. And because there is no visible tail to align
            // to, the popup keys keyboard is placed on the key itself, which is what the geometry of
            // the last preview must not interfere with.
            colors.setKeyPreviewBackground(keyPreviewView, key.getHeight() - mParams.mPreviewOffset);
            mParams.clearGeometry();
        }
        final Float widthRatio = bubbleAboveKey ? colors.getKeyPreviewWidthRatio() : null;
        final Float heightRatio = bubbleAboveKey ? colors.getKeyPreviewHeightRatio() : null;
        final boolean fixedSize = widthRatio != null && heightRatio != null;
        // A fixed-size bubble overwrites both wrap-content dimensions below.
        int previewWidth = 0;
        int previewHeight = 0;
        if (!singleMeasure || !fixedSize) {
            keyPreviewView.measure(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            previewWidth = keyPreviewView.getMeasuredWidth();
            previewHeight = keyPreviewView.getMeasuredHeight();
        }
        if (bubbleAboveKey) {
            if (fixedSize) {
                // REA fork: the design sizes the bubble from the key it previews instead of from the
                // preview style's own drawable (35dp, shared with every other theme). The view still
                // reaches down over the key, so the clipped tail becomes its bottom padding: that is
                // what keeps the letter in the painted part and centres it there.
                final int tail = key.getHeight() - mParams.mPreviewOffset;
                previewWidth = Math.round(key.getDrawWidth() * widthRatio);
                previewHeight = Math.round(key.getHeight() * heightRatio) + tail;
                keyPreviewView.setPadding(0, 0, 0, tail);
                keyPreviewView.measure(
                        View.MeasureSpec.makeMeasureSpec(previewWidth, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(previewHeight, View.MeasureSpec.EXACTLY));
            }
        } else {
            colors.setBackground(keyPreviewView, ColorType.KEY_PREVIEW_BACKGROUND);
            mParams.setGeometry(keyPreviewView);
        }
        int keyDrawWidth = key.getDrawWidth();
        int originX = CoordinateUtils.x(originCoords);
        // The key preview is horizontally aligned with the center of the visible part of the
        // parent key. If it doesn't fit in this {@link KeyboardView}, it is moved inward to fit and
        // the left/right background is used if such background is specified.
        int keyPreviewPosition;
        int previewX = key.getDrawX() - (previewWidth - keyDrawWidth) / 2 + originX;
        if (previewX < originX) {
            previewX = originX;
            keyPreviewPosition = KeyPreviewView.POSITION_LEFT;
        } else if (previewX > fullKeyboardViewWidth - previewWidth + originX) {
            previewX = fullKeyboardViewWidth - previewWidth + originX;
            keyPreviewPosition = KeyPreviewView.POSITION_RIGHT;
        } else {
            keyPreviewPosition = KeyPreviewView.POSITION_MIDDLE;
        }
        boolean hasPopupKeys = (key.getPopupKeys() != null);
        keyPreviewView.setPreviewBackground(hasPopupKeys, keyPreviewPosition);

        // The key preview is placed vertically above the top edge of the parent key with an
        // arbitrary offset.
        int previewY = key.getY() - previewHeight + key.getHeight() - mParams.mPreviewOffset
                + CoordinateUtils.y(originCoords);

        ViewLayoutUtils.placeViewAt(keyPreviewView, previewX, previewY, previewWidth, previewHeight);
        keyPreviewView.setPivotX(previewWidth / 2.0f);
        keyPreviewView.setPivotY(previewHeight);
    }

    private void showKeyPreview(final Key key, final KeyPreviewView keyPreviewView,
            final boolean refined, final boolean visible) {
        if (refined) {
            // Anchor the short rise to the visible bubble, excluding its transparent tail.
            keyPreviewView.setPivotY(keyPreviewView.getMeasuredHeight() - keyPreviewView.getPaddingBottom());
            final PreviewEntrance entrance = PreviewEntrance.choose(visible,
                    Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled());
            if (entrance == PreviewEntrance.RISE) {
                keyPreviewView.setScaleX(0.94f);
                keyPreviewView.setScaleY(0.91f);
                keyPreviewView.animate().scaleX(1f).scaleY(1f).setDuration(65)
                        .setInterpolator(DarkPreview.EASE_OUT).start();
            } else if (entrance == PreviewEntrance.INSTANT) {
                if (visible) keyPreviewView.animate().cancel();
                keyPreviewView.setScaleX(1f);
                keyPreviewView.setScaleY(1f);
            }
        }
        keyPreviewView.setVisibility(View.VISIBLE);
        mShowingKeyPreviewViews.put(key, keyPreviewView);
    }

}
