/*
 * Copyright (C) 2010 The Android Open Source Project
 * modified
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */

package helium314.keyboard.keyboard;

import helium314.keyboard.latin.BuildConfig;
import helium314.keyboard.latin.LabsKeyBoost;
import helium314.keyboard.latin.LabsTouchOffset;

/**
 * This class handles key detection.
 */
public class KeyDetector {
    private final int mKeyHysteresisDistanceSquared;
    private final int mKeyHysteresisDistanceForSlidingModifierSquared;

    private Keyboard mKeyboard;
    private int mCorrectionX;
    private int mCorrectionY;

    public KeyDetector() {
        this(0.0f /* keyHysteresisDistance */, 0.0f /* keyHysteresisDistanceForSlidingModifier */);
    }

    /**
     * Key detection object constructor with key hysteresis distances.
     *
     * @param keyHysteresisDistance if the pointer movement distance is smaller than this, the
     * movement will not be handled as meaningful movement. The unit is pixel.
     * @param keyHysteresisDistanceForSlidingModifier the same parameter for sliding input that
     * starts from a modifier key such as shift and symbols key.
     */
    public KeyDetector(final float keyHysteresisDistance,
            final float keyHysteresisDistanceForSlidingModifier) {
        mKeyHysteresisDistanceSquared = (int)(keyHysteresisDistance * keyHysteresisDistance);
        mKeyHysteresisDistanceForSlidingModifierSquared = (int)(
                keyHysteresisDistanceForSlidingModifier * keyHysteresisDistanceForSlidingModifier);
    }

    public void setKeyboard(final Keyboard keyboard, final float correctionX,
            final float correctionY) {
        if (keyboard == null) {
            throw new NullPointerException();
        }
        mCorrectionX = (int)correctionX;
        mCorrectionY = (int)correctionY;
        mKeyboard = keyboard;
    }

    public int getKeyHysteresisDistanceSquared(final boolean isSlidingFromModifier) {
        return isSlidingFromModifier
                ? mKeyHysteresisDistanceForSlidingModifierSquared : mKeyHysteresisDistanceSquared;
    }

    public int getTouchX(final int x) {
        return x + mCorrectionX;
    }

    // TODO: Remove vertical correction.
    public int getTouchY(final int y) {
        return y + mCorrectionY;
    }

    // Reused by one tracker. No key or coordinates are retained, just the applied offset.
    static final class PointerHit {
        int offsetY;

        Key detect(final KeyDetector detector, final int x, final int y) {
            offsetY = 0;
            final Key raw = detector.detectHitKey(x, y);
            if (!"labs".equals(BuildConfig.BUILD_TYPE) || raw == null
                    || !Character.isLetter(raw.getCode())) return raw;
            final int touchY = detector.getTouchY(y);
            final int offset = LabsTouchOffset.INSTANCE.correctionPx(detector.mKeyboard, touchY);
            if (offset == 0) return raw;

            // A shift must start and end on letters. Only search again across a hitbox edge.
            final Key shifted = raw.isOnKey(detector.getTouchX(x), touchY - offset)
                    ? raw : detector.detectHitKey(x, y - offset);
            if (shifted == null || !Character.isLetter(shifted.getCode())) return raw;
            offsetY = offset;
            return shifted;
        }
    }

    public Keyboard getKeyboard() {
        return mKeyboard;
    }

    public boolean alwaysAllowsKeySelectionByDraggingFinger() {
        return false;
    }

    /**
     * Detect the key whose hitbox the touch point is in.
     *
     * @param x The x-coordinate of a touch point
     * @param y The y-coordinate of a touch point
     * @return the key that the touch point hits.
     */
    public Key detectHitKey(final int x, final int y) {
        return detectHitKey(x, y, false);
    }

    /**
     * Detect the key for a touch point, optionally applying the labs-only predicted-key boost.
     *
     * <p>The precedence rule lives here so that every caller keeps the normal rule unless it
     * explicitly opts in (the pointer tracker does so for touch-down events only). The labs
     * object returns null on release builds and when the Labs setting is off, so this method is
     * identical to the two-argument version there.
     *
     * @param x The x-coordinate of a touch point
     * @param y The y-coordinate of a touch point
     * @param allowBoost whether the predicted key may take precedence
     * @return the key that the touch point hits.
     */
    public Key detectHitKey(final int x, final int y, final boolean allowBoost) {
        if (mKeyboard == null) {
            return null;
        }
        final int touchX = getTouchX(x);
        final int touchY = getTouchY(y);

        if (allowBoost) {
            final Key boostedKey = LabsKeyBoost.INSTANCE.boostedKey(mKeyboard, touchX, touchY);
            if (boostedKey != null) {
                return boostedKey;
            }
        }

        int minDistance = Integer.MAX_VALUE;
        Key primaryKey = null;
        for (final Key key: mKeyboard.getNearestKeys(touchX, touchY)) {
            // An edge key always has its enlarged hitbox to respond to an event that occurred in
            // the empty area around the key. (@see Key#markAsLeftEdge(KeyboardParams)} etc.)
            if (!key.isOnKey(touchX, touchY)) {
                continue;
            }
            final int distance = key.squaredDistanceToEdge(touchX, touchY);
            if (distance > minDistance) {
                continue;
            }
            // To take care of hitbox overlaps, we compare key's code here too.
            if (primaryKey == null || distance < minDistance
                    || key.getCode() > primaryKey.getCode()) {
                minDistance = distance;
                primaryKey = key;
            }
        }
        return primaryKey;
    }
}
