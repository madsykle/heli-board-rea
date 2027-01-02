// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.text.InputType
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import helium314.keyboard.latin.StripRemoveGesture.Result
import helium314.keyboard.latin.utils.ToolbarMode
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabsStripTest {
    @Test
    fun revealIsMonotoneAndPreservesCorrectionContrast() {
        val curve = LabsRevealCurve
        assertEquals(0f, curve.getInterpolation(0f))
        assertEquals(0.875f, curve.getInterpolation(0.5f))
        assertEquals(1f, curve.getInterpolation(1f))
        for (i in 1..100)
            assertTrue(curve.getInterpolation(i / 100f) >= curve.getInterpolation((i - 1) / 100f))
        assertEquals(0.8f, curve.stripStart(false))
        assertEquals(0.94f, curve.stripStart(true))
    }

    @Test
    fun overflowSlidesRemoveOnlyTheStyleShiftAndRespectAccessibility() {
        assertEquals(null, overflowSlideOffset(false, false, -87, 8))
        assertEquals(null, overflowSlideOffset(true, true, -87, 8))
        assertEquals(0, overflowSlideOffset(true, false, -8, 8))
        val shift = requireNotNull(overflowSlideOffset(true, false, -87, 8))
        assertEquals(-79, shift)
        for (row in 1..3) {
            val release = row * 120 + 60 + 8
            assertEquals(row - 1, (release + shift - 8) / 120)
            assertEquals(row, (release - 8) / 120)
        }
    }

    @Test
    fun overflowCellExcludesGapsAndOutsideReleases() {
        fun inside(x: Int, y: Int) = overflowCellContains(x, y, 10, 120, 300, 110)
        assertTrue(inside(10, 120))
        assertTrue(inside(309, 229))
        assertFalse(inside(310, 170))
        assertFalse(inside(9, 170))
        assertFalse(inside(120, 119))
        assertFalse(inside(120, 230))
    }

    @Test
    fun overflowMatchesShareOneDenominatorAndLeaveStripHistoryAlone() {
        val trial = StripTrial()
        val before = trial.counts.snapshot()
        trial.slide(false, true)
        trial.slide(true, true)
        trial.slide(true, false)
        trial.slide(false, false)
        assertEquals(OverflowCounts(4, 2, 2), trial.counts.overflow)
        assertTrue(trial.dirty)
        assertEquals(OverflowCounts(), before.overflow)
        assertContentEquals(before.values, trial.counts.values)
        trial.saved()
        assertFalse(trial.dirty)
    }

    @Test
    fun binNeedsOneCompleteTapAndCannotReuseAnEarlierPress() {
        val gesture = StripRemoveGesture()
        fun down() = assertEquals(Result.CONSUME, gesture.handle(MotionEvent.ACTION_DOWN, true))
        fun up() = gesture.handle(MotionEvent.ACTION_UP, true)
        // The listener is first installed during a long press, after its DOWN.
        assertEquals(Result.PASS, up())
        down()
        assertEquals(Result.REMOVE, up())
        assertEquals(Result.PASS, up())
        down()
        assertEquals(Result.CONSUME, gesture.handle(MotionEvent.ACTION_CANCEL, true))
        assertEquals(Result.PASS, up())
        down()
        assertEquals(Result.PASS, gesture.handle(MotionEvent.ACTION_DOWN, false))
        assertEquals(Result.PASS, up())
    }

    @Test
    fun draggingOffTheBinOrAddingAPointerCannotPickOrRemove() {
        val gesture = StripRemoveGesture()
        for (action in listOf(MotionEvent.ACTION_MOVE, MotionEvent.ACTION_POINTER_DOWN)) {
            assertEquals(Result.CONSUME, gesture.handle(MotionEvent.ACTION_DOWN, true))
            assertEquals(Result.CONSUME, gesture.handle(action, action == MotionEvent.ACTION_POINTER_DOWN))
            assertEquals(Result.CONSUME, gesture.handle(MotionEvent.ACTION_UP, true))
        }
        assertEquals(Result.CONSUME, gesture.handle(MotionEvent.ACTION_DOWN, true))
        assertEquals(Result.CONSUME, gesture.handle(MotionEvent.ACTION_UP, false))
        assertEquals(Result.PASS, gesture.handle(MotionEvent.ACTION_DOWN, false))
        assertEquals(Result.PASS, gesture.handle(MotionEvent.ACTION_UP, false))
    }

    @Test
    fun dailyRefinementsKeepComparisonHistorySeparateAndFlushBeforeSwitching() {
        var tosses = 0
        val mode = RefinementMode("sample_") { ++tosses % 2 == 0 }
        val trial = UrlStripTrial(mode::choose)
        val saved = mutableListOf<String>()
        fun select(compare: Boolean) = mode.select(compare) {
            saved += mode.prefix
            trial.stop(true)
        }
        assertTrue(select(false))
        repeat(4) {
            trial.start(false)
            assertTrue(trial.hidden)
        }
        assertEquals(0, tosses)
        assertTrue(select(true))
        assertEquals("sample_", mode.prefix)
        trial.start(true)
        assertFalse(trial.hidden)
        assertFalse(select(true))
        trial.start(true)
        assertFalse(trial.hidden)
        assertEquals(1, tosses)
        trial.start(false)
        assertTrue(trial.hidden)
        assertTrue(select(false))
        assertEquals(listOf("sample_daily_", "sample_"), saved)
        assertEquals("sample_daily_", mode.prefix)
    }

    @Test
    fun compactUrlTracksOneHeightPerFieldAndRevealsAutofillUntilFieldChange() {
        var tosses = 0
        val trial = UrlStripTrial { ++tosses == 1 }
        trial.measure(600, 130)
        assertFalse(trial.dirty)
        trial.start(false)
        assertTrue(trial.hidden)
        trial.measure(600, 130)
        trial.measure(600, 0)
        trial.measure(610, 0)
        assertContentEquals(longArrayOf(0, 0, 1, 610), trial.totals)
        trial.autofill()
        assertFalse(trial.hidden)
        trial.stop(false)
        trial.start(true)
        assertFalse(trial.hidden)
        trial.measure(610, 130)
        trial.stop(true)
        trial.start(false)
        trial.measure(610, 0)
        trial.measure(610, 130)
        assertContentEquals(longArrayOf(1, 740, 1, 740), trial.totals)
        assertEquals(2, tosses)
    }

    @Test
    fun singleMeasurementNeedsACompleteFixedSizeBubble() {
        assertTrue(fixedPreview(true, 1.7f, 1.55f))
        assertFalse(fixedPreview(false, 1.7f, 1.55f))
        for (invalid in listOf(null, 0f, Float.NaN, Float.POSITIVE_INFINITY, -1f)) {
            assertFalse(fixedPreview(true, invalid, 1.55f))
            assertFalse(fixedPreview(true, 1.7f, invalid))
        }
    }

    @Test
    fun previewRefreshKeepsItsRiseAndDisabledMotionAlwaysUsesFullScale() {
        assertEquals(PreviewEntrance.RISE, PreviewEntrance.choose(false, true))
        assertEquals(PreviewEntrance.KEEP, PreviewEntrance.choose(true, true))
        assertEquals(PreviewEntrance.INSTANT, PreviewEntrance.choose(true, false))
        assertEquals(PreviewEntrance.INSTANT, PreviewEntrance.choose(false, false))
    }

    @Test
    fun previewCountersKeepBothHistoricBlocksAndAppendNewPairs() {
        val counts = PreviewCounts()
        for (arm in listOf(false, true)) {
            for (metric in PreviewMetric.entries) counts.add(arm, metric, if (arm) 2L else 1L)
        }
        assertContentEquals(LongArray(7) { 1L } + LongArray(7) { 2L }, counts.values.copyOf(14))
        assertTrue(counts.values.drop(14).chunked(2).all { it == listOf(1L, 2L) })
        assertEquals(7, PreviewMetric.INPUT_MS.ordinal)
    }

    @Test
    fun highlightBandNeedsAnExactPixelBoundary() {
        for (density in listOf(1f, 2f, 3f, 4f))
            assertTrue(LabsKeyRendering.supportedDensity(density))
        for (density in listOf(0f, -1f, 1.5f, 2.625f, Float.NaN, Float.POSITIVE_INFINITY))
            assertFalse(LabsKeyRendering.supportedDensity(density))
    }

    @Test
    fun highlightPairsCountDrawnFieldsOnceAcrossRestartsAndReloads() {
        var tosses = 0
        val mode = RefinementMode("grid_") { ++tosses == 1 }
        mode.select(true) {}
        val trial = highlightTrial(mode)
        // An older build recorded time and draws but cannot tell us how many fields drew.
        trial.counts.add(false, PreviewMetric.GRID_DRAWS, 20)
        trial.start(false)
        assertTrue(trial.single)
        trial.gridDraw(-1)
        assertFalse(trial.gridDrawn)
        trial.gridDraw(20)
        trial.stop(false)
        trial.start(true)
        assertTrue(trial.gridDrawn)
        assertTrue(trial.single)
        trial.gridDraw(30)
        assertEquals(1L, trial.counts[true, PreviewMetric.GRID_FIELDS])
        assertEquals(2L, trial.counts[true, PreviewMetric.GRID_DRAWS])

        val next = highlightTrial(mode)
        trial.counts.values.copyInto(next.counts.values)
        next.start(false)
        assertFalse(next.single)
        assertFalse(next.gridDrawn)
        next.stop(true) // A hidden field never drew, so the pair is still open.
        next.gridDraw(10)
        next.start(true)
        assertFalse(next.single)
        assertEquals(1, tosses)
        next.gridDraw(40)
        assertEquals(1L, next.counts[false, PreviewMetric.GRID_FIELDS])
        assertEquals(21L, next.counts[false, PreviewMetric.GRID_DRAWS])
        next.start(false)
        assertFalse(next.gridDrawn)
        assertFalse(next.single)
        next.gridDraw(50)
        next.start(false)
        assertTrue(next.single)
        next.gridDraw(60)
        assertEquals(2, tosses)
        for (arm in listOf(false, true)) assertEquals(2L, next.counts[arm, PreviewMetric.GRID_FIELDS])
    }

    @Test
    fun dailyHighlightsStayOnAndOtherRefinementsKeepIndependentChoices() {
        var tosses = 0
        val mode = RefinementMode("grid_") { ++tosses > 0 }
        val trial = highlightTrial(mode)
        mode.select(false) {}
        repeat(4) {
            trial.start(false)
            assertTrue(trial.single)
            trial.gridDraw(10)
        }
        assertEquals(0, tosses)
        mode.select(true) { trial.stop(true) }
        repeat(3) { assertTrue(mode.choose()) }
        assertEquals(3, tosses)
    }

    @Test
    fun gridTimingsStayInTheirAssignedFieldAndSeparateFromPreviewData() {
        var tosses = 0
        val rendering = PreviewTrial { ++tosses == 1 }
        val previews = PreviewTrial { true }
        previews.start(false)
        rendering.gridDraw(50)
        rendering.start(false)
        rendering.gridDraw(200)
        rendering.gridDraw(-1)
        rendering.stop(false)
        rendering.gridDraw(500)
        rendering.start(true)
        rendering.gridDraw(300)
        assertEquals(1, tosses)
        rendering.stop(true)
        rendering.start(false)
        rendering.gridDraw(700)
        assertEquals(2L, rendering.counts[true, PreviewMetric.GRID_DRAWS])
        assertEquals(500L, rendering.counts[true, PreviewMetric.GRID_NS])
        assertEquals(1L, rendering.counts[false, PreviewMetric.GRID_DRAWS])
        assertEquals(700L, rendering.counts[false, PreviewMetric.GRID_NS])
        assertTrue(rendering.dirty)
        assertTrue(previews.counts.values.all { it == 0L })
    }

    @Test
    fun inputTimerIgnoresUntimedAndDismissedPreviewsAndOldFields() {
        val trial = PreviewTrial { true }
        trial.start(false)
        val token = trial.generation
        for (ms in listOf(-1L, 0L, 8L, 9L, 16L, 17L)) {
            trial.setup(true, 10)
            trial.finishFrame(token, true, 40, ms)
        }
        trial.setup(true, 10)
        trial.finishFrame(token, false, 40, 20)
        trial.start(true)
        trial.finishFrame(token, true, 40, 30)
        fun n(metric: PreviewMetric) = trial.counts[true, metric]
        assertEquals(6L, n(PreviewMetric.DRAWN))
        assertEquals(1L, n(PreviewMetric.MISSED))
        assertEquals(2L, n(PreviewMetric.INPUT_FAST))
        assertEquals(2L, n(PreviewMetric.INPUT_MID))
        assertEquals(1L, n(PreviewMetric.INPUT_SLOW))
        assertEquals(50L, n(PreviewMetric.INPUT_MS))
        assertEquals(0L, trial.counts[false, PreviewMetric.INPUT_MS])
    }

    @Test
    fun hidingBeforeDrawSettlesAllPointersOnceInTheirOriginalArm() {
        var tosses = 0
        val trial = PreviewTrial { ++tosses == 1 }
        trial.start(false)
        val old = trial.generation
        trial.setup(false, 10)
        trial.setup(true, 10)
        trial.setup(true, 10)
        trial.finishFrame(old, true, 1200, 5)
        trial.stop(false)
        trial.saved()
        trial.stop(false)
        trial.finishFrame(old, false, 1400)
        assertFalse(trial.dirty)
        trial.start(true)
        assertEquals(1, tosses)
        trial.setup(true, 10)
        trial.finishFrame(old, true, 1800, 30)
        trial.start(false) // Direct field replacement without an intervening hide.
        assertFalse(trial.single)
        assertEquals(1L, trial.counts[true, PreviewMetric.DRAWN])
        assertEquals(3L, trial.counts[true, PreviewMetric.MISSED])
        assertEquals(5L, trial.counts[true, PreviewMetric.INPUT_MS])
        trial.setup(false, 20)
        trial.finishFrame(trial.generation, true, 1300, 6)
        trial.finishFrame(trial.generation, false, 1500)
        trial.stop(true)
        assertEquals(1L, trial.counts[false, PreviewMetric.DRAWN])
        assertEquals(0L, trial.counts[false, PreviewMetric.MISSED])
    }

    @Test
    fun reattachingRejectsOldWindowReportsWithoutReassigningTheField() {
        val trial = PreviewTrial { true }
        trial.start(false)
        val first = trial.beginWindow()
        trial.gridDraw(10)
        trial.setup(true, 10)
        val press = trial.generation
        val second = trial.beginWindow()
        assertFalse(trial.gridDrawnInWindow)
        trial.gridDraw(20)
        assertTrue(trial.gridDrawnInWindow)
        trial.windowFrame(first, 90_000_000, true, 120f, 5)
        trial.windowFrame(second, 10_000_000, true, 60f, 0)
        trial.finishFrame(press, false, 1000)
        trial.stop(false)
        trial.start(true)
        assertFalse(trial.gridDrawnInWindow)
        trial.windowFrame(second, 90_000_000, true, 120f, 5)
        trial.gridDraw(30)
        fun n(metric: PreviewMetric) = trial.counts[true, metric]
        assertEquals(1L, n(PreviewMetric.GRID_FIELDS))
        assertEquals(3L, n(PreviewMetric.GRID_DRAWS))
        assertEquals(1L, n(PreviewMetric.WARM))
        assertEquals(0L, n(PreviewMetric.OVER_ONE))
        assertEquals(0L, n(PreviewMetric.REPORTS_LOST))
        assertEquals(60L, n(PreviewMetric.MAX_HZ))
        assertEquals(1L, n(PreviewMetric.MISSED))
    }

    @Test
    fun warmFramesUseTheActiveRateAndSeparateDroppedReports() {
        val trial = PreviewTrial { false }
        trial.start(false)
        val token = trial.beginWindow()
        fun n(metric: PreviewMetric) = trial.counts[false, metric]
        trial.windowFrame(token, 90_000_000, false, 60f, 2)
        trial.windowFrame(token, -1, true, 60f, 0)
        for (hz in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY))
            trial.windowFrame(token, 15_000_000, true, hz, 0)
        assertEquals(0L, n(PreviewMetric.WARM))
        assertEquals(2L, n(PreviewMetric.REPORTS_LOST))
        trial.windowFrame(token, 15_000_000, true, 60f, 0)
        trial.windowFrame(token, 15_000_000, true, 90f, 0)
        trial.windowFrame(token, 23_000_000, true, 90f, 1)
        trial.windowFrame(token, 10_000_000, true, 100f, 0)
        trial.windowFrame(token, 20_000_000, true, 100f, 0)
        trial.stop(true)
        trial.windowFrame(token, 80_000_000, true, 120f, 5)
        trial.start(false)
        trial.windowFrame(token, 80_000_000, true, 120f, 5)
        assertEquals(5L, n(PreviewMetric.WARM))
        assertEquals(3L, n(PreviewMetric.OVER_ONE))
        assertEquals(1L, n(PreviewMetric.OVER_TWO))
        assertEquals(3L, n(PreviewMetric.REPORTS_LOST))
        assertEquals(60L, n(PreviewMetric.MIN_HZ))
        assertEquals(100L, n(PreviewMetric.MAX_HZ))
        assertEquals(0L, trial.counts[true, PreviewMetric.WARM])
    }

    @Test
    fun previewTimingsSeparateFirstUseAndReuseAndRejectStaleDraws() {
        var tosses = 0
        val trial = PreviewTrial { ++tosses == 1 }
        trial.setup(true, 11000)
        assertFalse(trial.dirty)
        trial.start(false)
        val old = trial.generation
        trial.setup(false, 200000)
        trial.finishFrame(old, true, 1000000)
        trial.stop(false)
        trial.start(true)
        assertEquals(1, tosses)
        trial.finishFrame(old, true, 1000000)
        trial.setup(true, 90000)
        trial.finishFrame(trial.generation, false, 800000)
        trial.stop(true)
        trial.start(true)
        assertEquals(2, tosses)
        trial.setup(true, 50000)
        trial.finishFrame(trial.generation, true, 900000)
        assertEquals(1L, trial.counts[true, PreviewMetric.NEW])
        assertEquals(200L, trial.counts[true, PreviewMetric.NEW_SETUP_US])
        assertEquals(90L, trial.counts[true, PreviewMetric.SETUP_US])
        assertEquals(1L, trial.counts[true, PreviewMetric.DRAWN])
        assertEquals(1L, trial.counts[true, PreviewMetric.MISSED])
        assertEquals(1000L, trial.counts[true, PreviewMetric.DRAW_US])
        assertEquals(50L, trial.counts[false, PreviewMetric.SETUP_US])
        assertEquals(900L, trial.counts[false, PreviewMetric.DRAW_US])
    }

    @Test
    fun glideSlotsFollowDecoderOrderRegardlessOfFloatingPreviewOrCapitalisation() {
        val layouts = listOf(intArrayOf(-1, -1, -1), intArrayOf(-1, 0, -1),
            intArrayOf(1, 0, -1), intArrayOf(1, 0, 2))
        for (size in listOf(4, 3, 2, 1, 0, 12)) {
            val slots = glideSlots(size)
            assertContentEquals(layouts[minOf(size, 3)], slots.indices)
            assertEquals(minOf(size, 3), slots.overflow)
            assertEquals((0 until size).toList(),
                slots.indices.filter { it >= 0 }.sorted() + (slots.overflow until size))
        }
    }

    @Test
    fun glideIgnoresFallbackStaleObsoleteTailAndCancelledUpdates() {
        val trial = GlideTrial()
        val feature = GlideFeature.CENTER
        trial.field(feature.bit, false, false)
        fun update(id: Int, fresh: Boolean = true, batch: Boolean = true,
                   obsolete: Boolean = false, tail: Boolean = false) =
            trial.update(id, fresh, batch, obsolete, tail)
        trial.start(7)
        assertFalse(update(6))
        assertFalse(update(7, fresh = false))
        assertFalse(update(7, batch = false))
        assertFalse(update(7, obsolete = true))
        assertFalse(update(7, tail = true))
        trial.drewCenter(7)
        trial.end(10)
        assertFalse(update(7))
        trial.start(9)
        assertTrue(update(9))
        trial.interrupt()
        assertFalse(update(9))
        trial.start(10)
        assertFalse(update(9))
        assertTrue(update(10))
        trial.drewCenter(9)
        trial.end(100)
        trial.drewCenter(10)
        fun n(metric: GlideMetric) = trial.counts[feature, GlideArm.DAILY, metric]
        assertEquals(3L, n(GlideMetric.STARTS))
        assertEquals(1L, n(GlideMetric.CANCELS))
        assertEquals(2L, n(GlideMetric.FINISHED))
        assertEquals(1L, n(GlideMetric.LIVE))
        assertEquals(0L, n(GlideMetric.CENTERED))
    }

    @Test
    fun glideCountsOncePerGestureAndSeparatesDailyFromFieldComparison() {
        var tosses = 0
        val trial = GlideTrial { ++tosses % 2 == 0 }
        val trail = GlideFeature.TRAIL
        val center = GlideFeature.CENTER
        val mask = trail.bit or center.bit
        trial.start(1)
        trial.drewTrail()
        assertFalse(trial.update(1, true, true, false, false))
        assertFalse(trial.dirty)
        trial.field(mask, true, false)
        trial.field(mask, true, true)
        assertEquals(2, tosses)
        assertTrue(trial.applied(center))
        assertFalse(trial.applied(trail))
        trial.start(3)
        repeat(3) {
            trial.drewTrail()
            assertTrue(trial.update(3, true, true, false, false))
            trial.drewCenter(3)
        }
        trial.end(100)
        trial.end(101)
        trial.nextKey(true, 1600)
        trial.nextKey(true, 1600)
        assertEquals(1L, trial.counts[trail, GlideArm.OFF, GlideMetric.TRAILS])
        assertEquals(1L, trial.counts[center, GlideArm.ON, GlideMetric.CENTERED])
        assertEquals(1L, trial.counts[center, GlideArm.ON, GlideMetric.DELETES])
        trial.field(mask, false, false)
        assertTrue(trial.applied(center) && trial.applied(trail))
        trial.start(5)
        trial.end(100)
        trial.nextKey(false, 120)
        trial.nextKey(true, 121)
        trial.start(7)
        trial.end(200)
        trial.nextKey(true, 1701)
        assertEquals(0L, trial.counts[center, GlideArm.DAILY, GlideMetric.DELETES])
        assertEquals(2L, trial.counts[trail, GlideArm.DAILY, GlideMetric.FINISHED])
        trial.field(0, false, false)
        assertFalse(trial.applied(center) || trial.applied(trail))
    }

    @Test
    fun undoRequiresTheEntireEditorWindowIncludingOneSeparator() {
        fun matches(window: CharSequence?) = matchesUndoSuffix(window, "abc", " ")
        assertTrue(matches(StringBuilder("abc ")))
        assertFalse(matches(null))
        assertFalse(matches("bc "))
        assertFalse(matches("xabc "))
        assertFalse(matches("abc"))
        assertFalse(matches("Abc "))
        assertFalse(matches("abc."))
        assertFalse(matchesUndoSuffix(" ", "", " "))
        assertFalse(matchesUndoSuffix("abc", "abc", ""))
        assertFalse(matchesUndoSuffix("abc. ", "abc", ". "))
        assertFalse(matchesUndoSuffix("abc\uD800", "abc", "\uD800"))
    }

    @Test
    fun undoReadsUtf16UnitsAndOnlyEditsOnceAfterAFreshMatch() {
        val guard = UndoGuard()
        val editor = StringBuilder("prefix a🙂b🚀")
        val committed = StringBuilder("a🙂b")
        val separator = "🚀"
        val length = committed.length + separator.length
        var token = guard.arm(editor.length, 100)
        fun beforeCursor() = editor.subSequence(editor.length - length, editor.length)
        fun tap(): Boolean {
            if (!matchesUndoSuffix(beforeCursor(), committed, separator)) {
                guard.cancel()
                return false
            }
            if (!guard.consume(token, editor.length, editor.length, 101)) return false
            editor.replace(editor.length - length, editor.length, "axb🚀")
            return true
        }
        assertEquals(6, length)
        assertTrue(matchesUndoSuffix(beforeCursor(), committed, separator))
        editor[editor.length - length] = 'x'
        assertFalse(tap())
        assertEquals("prefix x🙂b🚀", editor.toString())
        editor[editor.length - length] = 'a'
        assertFalse(tap())
        token = guard.arm(editor.length, 101)
        assertTrue(tap())
        assertEquals("prefix axb🚀", editor.toString())
        assertFalse(tap())
    }

    @Test
    fun undoDoesNotInsertWhenSelectionIsRejectedOrStale() {
        var range = 8 to 8
        var commits = 0
        fun attempt(start: Int = 4, selectable: Boolean = true, matches: Boolean = true,
                    active: Boolean = true, accepted: Boolean = true) =
            replaceUndoSelection(start, 8, { a, b ->
                if (selectable) range = a to b
                selectable
            }, { range == (4 to 8) }, { matches }, { active }, {
                commits++
                accepted
            }, {}, { true }, {})
        assertFalse(attempt(start = -1))
        assertFalse(attempt(selectable = false))
        assertFalse(attempt(matches = false))
        assertEquals(8 to 8, range)
        assertFalse(attempt(active = false))
        assertEquals(8 to 8, range)
        assertEquals(0, commits)
        assertFalse(attempt(accepted = false))
        assertEquals(8 to 8, range)
        assertEquals(1, commits)
        assertTrue(attempt())
        assertEquals(2, commits)
    }

    @Test
    fun undoRestoresOnlyItsOwnSelectionAndAlwaysRefreshesAfterBatchFailure() {
        var range = 8 to 8
        var refreshed = 0
        fun attempt(move: Boolean, failBatch: Boolean) =
            replaceUndoSelection(4, 8, { a, b -> range = a to b; true },
                { range == (4 to 8) }, { true }, { true }, { true },
                { if (failBatch) error("editor disconnected") },
                { if (move) range = 2 to 5; false }, { refreshed++ })
        assertFalse(attempt(move = true, failBatch = false))
        assertEquals(2 to 5, range)
        assertFalse(attempt(move = false, failBatch = false))
        assertEquals(8 to 8, range)
        kotlin.test.assertFailsWith<IllegalStateException> { attempt(move = false, failBatch = true) }
        assertEquals(8 to 8, range)
        assertEquals(3, refreshed)
    }

    @Test
    fun undoIgnoresOnlyLateIntermediateCursorUpdatesBeforeTheSeparatorLands() {
        val guard = UndoGuard()
        val token = guard.arm(8, 10)
        assertTrue(guard.acceptsUpdate(token, 7, 7, true, true, 25))
        assertTrue(guard.acceptsUpdate(token, 8, 8, false, true, 35))
        assertFalse(guard.acceptsUpdate(token, 7, 7, true, true, 40))
        assertFalse(guard.acceptsUpdate(guard.arm(8, 10), 7, 7, false, false, 25))
        assertFalse(guard.acceptsUpdate(guard.arm(8, 10), 7, 7, true, true, 110))
        assertFalse(guard.acceptsUpdate(guard.arm(8, 10), 6, 7, false, true, 25))
    }

    @Test
    fun undoExpiresAtFiveSecondsAndCannotReviveAfterCursorMoves() {
        val guard = UndoGuard()
        val token = guard.arm(4, 100)
        assertTrue(guard.valid(token, 4, 4, 100))
        assertTrue(guard.valid(token, 4, 4, 5099))
        assertFalse(guard.consume(token, 4, 4, 5100))
        assertFalse(guard.valid(token, 4, 4, 5099))
        assertFalse(guard.valid(guard.arm(4, 100), 4, 4, 99))
        assertFalse(guard.valid(guard.arm(-1, 100), -1, -1, 101))
        for ((start, end) in listOf(3 to 3, 3 to 4, 4 to 5, -1 to -1)) {
            val current = guard.arm(4, 100)
            assertFalse(guard.valid(current, start, end, 101))
            assertFalse(guard.consume(current, 4, 4, 102))
        }
    }

    @Test
    fun undoRejectsOldCallbacksCancellationAndDuplicateTaps() {
        val guard = UndoGuard()
        assertFalse(guard.valid(0, 4, 4, 0))
        val old = guard.arm(4, 100)
        val current = guard.arm(4, 100)
        assertFalse(guard.consume(old, 4, 4, 101))
        assertTrue(guard.consume(current, 4, 4, 101))
        assertFalse(guard.consume(current, 4, 4, 101))
        val cancelled = guard.arm(4, 102)
        guard.cancel()
        assertFalse(guard.consume(cancelled, 4, 4, 102))
    }

    private fun slots(vararg candidates: String, correcting: Boolean = false, roles: Boolean = true,
                      extras: Int = 0) =
        stripSlots(candidates.size, correcting, roles, extras, { candidates[it] }) { candidates[it] == "🙂" }

    @Test
    fun externalActionsRequireTheCurrentVisibleAttachedRow() {
        for (current in listOf(false, true)) for (shown in listOf(false, true))
            for (attached in listOf(false, true)) {
                assertEquals(current && shown && attached, currentStripAction(current, shown, attached))
            }
    }

    @Test
    fun autofillUsesTheRealCloseWidthAfterPinnedToolsAndResizing() {
        // 480 dpi portrait, landscape and larger layouts. These are remaining strip widths.
        for (close in listOf(108, 144, 162)) {
            for (strip in listOf(945, 513, 192, close)) {
                assertEquals(AutofillFit(close - 90, 0), autofillFit(strip, strip - close, close, 90))
            }
        }
        assertEquals(AutofillFit(18, 7), autofillFit(320, 219, 108, 90))
        assertEquals(AutofillFit(48, 48), autofillFit(60, 0, 108, 90))
        assertEquals(null, autofillFit(0, 0, 108, 90))
        assertEquals(null, autofillFit(500, 500, 0, 90))
    }

    @Test
    fun returningFromClipboardRestoresOneRowEvenOnRepeatedVisits() {
        for (mode in listOf(ToolbarMode.EXPANDABLE, ToolbarMode.SUGGESTION_STRIP, ToolbarMode.TOOLBAR_KEYS)) {
            repeat(3) {
                assertEquals(null, toolbarOnStripReturn(parentVisible = false, refinedMode = mode))
                val toolbar = checkNotNull(toolbarOnStripReturn(parentVisible = true, refinedMode = mode))
                assertEquals(mode == ToolbarMode.TOOLBAR_KEYS, toolbar)
            }
        }
    }

    @Test
    fun hiddenAndUnrefinedStripsKeepParentVisibility() {
        for (visible in listOf(false, true)) {
            assertEquals(null, toolbarOnStripReturn(visible, null))
            assertEquals(null, toolbarOnStripReturn(visible, ToolbarMode.HIDDEN))
        }
    }

    @Test
    fun correctionPillFollowsTheCellAndClearsOnReuse() {
        val draws = mutableListOf<List<Float>>()
        fun render(enabled: Boolean, width: Int, height: Int) {
            drawCorrectionPill(enabled, width, height, 18) { left, top, right, bottom, radius ->
                draws.add(listOf(left, top, right, bottom, radius))
            }
        }
        render(true, 0, 0)
        render(true, 312, 120)
        render(false, 312, 120)
        render(true, 36, 120)
        render(true, 420, 108)
        assertEquals(listOf(
            listOf(18f, 15f, 294f, 105f, 45f),
            listOf(18f, 13.5f, 402f, 94.5f, 40.5f),
        ), draws)
    }

    @Test
    fun refinedPillFitsNarrowAndWideCellsAndClears() {
        val draws = mutableListOf<List<Float>>()
        fun render(active: Boolean, width: Int) {
            drawCorrectionPill(active, width, 120, 6, refinedDark = true) { l, t, r, b, radius ->
                draws.add(listOf(l, t, r, b, radius))
            }
        }
        render(true, 312)
        render(false, 312)
        render(true, 12)
        render(true, 64)
        assertEquals(listOf(
            listOf(6f, 18f, 306f, 102f, 42f),
            listOf(6f, 18f, 58f, 102f, 26f),
        ), draws)
    }

    @Test
    fun portraitCapsStayInsideTheirCellsAndKeepBothMarginsEqual() {
        for (panel in listOf(720, 1080, 1440)) {
            val cell = panel / 10
            for (gap in listOf(0, 4, 12, 16, 24)) {
                var previous = 0
                repeat(10) { column ->
                    val x = column * cell
                    val left = x + gap / 2
                    val right = x + cell - gap / 2
                    val drawnLeft = left + LabsDarkStyle.inset(left, panel, gap)
                    val drawnRight = right - LabsDarkStyle.inset(panel - right, panel, gap)
                    assertTrue(drawnLeft in x until drawnRight)
                    assertTrue(drawnRight <= x + cell)
                    assertTrue(drawnLeft >= previous)
                    previous = drawnRight
                }
                assertEquals(gap / 2 + LabsDarkStyle.inset(gap / 2, panel, gap), panel - previous)
            }
        }
        assertEquals(11, LabsDarkStyle.inset(8, 1080, 16))
        assertEquals(-8, LabsDarkStyle.inset(980, 1080, 16))
        assertEquals(0, LabsDarkStyle.inset(22, 1080, 44))
        assertEquals(0, LabsDarkStyle.inset(0, 0, 0))
        assertEquals(0, LabsDarkStyle.inset(540, 1080, 16))
        assertEquals(0, LabsDarkStyle.trimModifier(90, 1080))
        assertEquals(119, 142 - LabsDarkStyle.trimModifier(142, 1080))
    }

    @Test
    fun refinedPortraitFitsTheReferenceWithoutCrossingOddGapCells() {
        for (gap in listOf(15, 16, 17, 18)) {
            val panel = 1080
            val width = 108 - gap
            repeat(10) { col ->
                val cell = col * 108
                val left = cell + gap / 2
                val right = left + width
                val start = left + LabsDarkStyle.inset(left, panel, gap)
                val end = right - LabsDarkStyle.inset(panel - right, panel, gap)
                assertTrue(start in cell until end && end <= cell + 108)
                if (col == 0) LabsDarkStyle.measureEdge(panel, left, start, true)
                LabsDarkStyle.measureCap(panel, width, end - start)
                if (col == 9) LabsDarkStyle.measureEdge(panel, panel - right, panel - end, false)
            }
            assertTrue(LabsDarkStyle.refinedError <= 2)
            assertTrue(LabsDarkStyle.refinedCapError <= LabsDarkStyle.originalCapError)
        }
    }

    @Test
    fun marginComparisonReplacesThePreviousLayout() {
        repeat(2) {
            LabsDarkStyle.measureEdge(1080, 8, 16, first = true)
            LabsDarkStyle.measureCap(1080, 92, 90)
            LabsDarkStyle.measureEdge(1080, 8, 16, first = false)
            assertEquals(3, LabsDarkStyle.originalCapError)
            assertEquals(1, LabsDarkStyle.refinedCapError)
            assertEquals(2, LabsDarkStyle.measuredEdges)
            assertEquals(22, LabsDarkStyle.originalError)
            assertEquals(6, LabsDarkStyle.refinedError)
        }
    }

    @Test
    fun darkStyleChecksRawEditorFlagsOnRestart() {
        val text = InputType.TYPE_CLASS_TEXT
        assertTrue(LabsDarkStyle.allowsField(text, 0))
        assertFalse(LabsDarkStyle.allowsField(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING))
        assertFalse(LabsDarkStyle.allowsField(0, 0))
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) {
            assertFalse(LabsDarkStyle.allowsField(text or variation, 0))
        }
        assertFalse(LabsDarkStyle.allowsField(InputType.TYPE_CLASS_NUMBER or
            InputType.TYPE_NUMBER_VARIATION_PASSWORD, 0))
    }

    @Test
    fun stripActionsRequireTheSameEntryAndUnchangedComposition() {
        assertTrue(currentStripComposition(true, "te", "te"))
        assertFalse(currentStripComposition(false, "te", "te"))
        assertFalse(currentStripComposition(true, "te", "tes"))
        assertFalse(currentStripComposition(true, "te", "Te"))
        assertFalse(currentStripComposition(true, "te", null))
        assertFalse(currentStripComposition(true, "", ""))
        assertFalse(currentStripComposition(true, null, null))
    }

    private fun without(words: List<String>, removed: String, correcting: Boolean = true,
                        roles: Boolean = true) =
        remainingStripCandidates(words.size, removed, correcting, roles, words::get) { it }

    @Test
    fun removingAlternativeRetainsTheOverrideAndActualCorrection() {
        val words = listOf("tst", "test", "Tst", "toast", "tent")
        val result = without(words, "toast")
        assertTrue(result.correcting)
        assertEquals(listOf("tst", "test", "Tst", "tent"), result.candidates)
        val row = slots(*result.candidates.toTypedArray(), correcting = result.correcting)
        assertContentEquals(intArrayOf(2, 1, 3), row.indices)
        assertEquals(listOf("tst", "test", "Tst", "toast", "tent"), words)
    }

    @Test
    fun removingCorrectionCannotHighlightAnAlternativeOrPromoteTheOverride() {
        val result = without(listOf("tst", "test", "Tst", "tent", "test"), "test")
        assertFalse(result.correcting)
        assertEquals(listOf("tst", "tent"), result.candidates)
        val row = slots(*result.candidates.toTypedArray(), correcting = result.correcting)
        assertContentEquals(intArrayOf(0, 1, -1), row.indices)
        val capitalized = without(listOf("test", "Test", "testing"), "Test")
        assertFalse(capitalized.correcting)
        assertEquals(listOf("test", "testing"), capitalized.candidates)
    }

    @Test
    fun removalPreservesTheTypedEntryEvenWhenTheDictionaryHasTheSameWord() {
        val result = without(listOf("te", "te", "te"), "te", correcting = false)
        assertEquals(listOf("te"), result.candidates)
        assertFalse(result.correcting)
        assertContentEquals(intArrayOf(0, -1, -1), slots(*result.candidates.toTypedArray()).indices)
        val control = without(listOf("tst", "test", "Tst"), "test", roles = false)
        assertFalse(control.correcting)
        assertEquals(listOf("tst", "Tst"), control.candidates)
    }

    @Test
    fun correctionBindsTheActualOverrideAndLeavesEngineOrderAlone() {
        val words = arrayOf("tst", "test", "Tst", "toast", "tent")
        val original = words.copyOf()
        val row = slots(*words, correcting = true)
        assertContentEquals(intArrayOf(2, 1, 3), row.indices)
        assertEquals(4, row.overflow)
        assertContentEquals(original, words)
    }

    @Test
    fun capitalizationOnlyDoesNotStealTheAlternative() {
        val row = slots("test", "Test", "testing", correcting = true)
        assertContentEquals(intArrayOf(0, 1, 2), row.indices)
        assertEquals(3, row.overflow)
    }

    @Test
    fun skipsRepeatedLiteralAndLeavesUnavailableChoicesBlank() {
        assertContentEquals(intArrayOf(0, 2, -1), slots("te", "te", "test", "test").indices)
        assertContentEquals(intArrayOf(0, -1, -1), slots("test", "test").indices)
        assertContentEquals(intArrayOf(0, 1, -1), slots("te", "test").indices)
    }

    @Test
    fun widthsAloneKeepTypingOrder() {
        assertContentEquals(intArrayOf(2, 1, 3), slots("te", "test", "ten", "tea", roles = false).indices)
        assertContentEquals(intArrayOf(-1, 1, -1), slots("te", "test", roles = false).indices)
    }

    @Test
    fun onlyContiguousExtraEmojiFitAndOverflowNeverSkipsAWord() {
        val row = slots("te", "test", "ten", "🙂", "tea", "🙂", extras = 2)
        assertContentEquals(intArrayOf(0, 1, 2, 3), row.indices)
        assertEquals(4, row.overflow)
        assertEquals(3, slots("te", "test", "ten", "🙂").overflow)
        assertEquals(3, slots("te", "test", "ten", "tea", "🙂", extras = 2).overflow)
    }

    private fun StripTrial.count(feature: StripFeature, metric: StripMetric, on: Boolean = true) =
        counts.values[counts.base(feature, on) + metric.ordinal]

    @Test
    fun disabledAndInterruptedFieldsCannotContribute() {
        val trial = StripTrial { error("disabled trial should never toss") }
        trial.start(0)
        trial.drawn(true)
        trial.commit(true)
        trial.revert()
        assertFalse(trial.dirty)
        assertTrue(trial.counts.values.all { it == 0L })
    }

    @Test
    fun everyEnabledCombinationAppliesInEveryFieldByDefault() {
        val trial = StripTrial { error("Everyday mode must never randomise") }
        for (mask in 0 until (1 shl StripFeature.entries.size)) {
            repeat(3) {
                trial.start(mask)
                assertEquals(mask, trial.treatment)
                trial.interrupt()
                trial.start(mask)
                assertEquals(mask, trial.treatment)
                trial.finish()
            }
        }
    }

    @Test
    fun quotesSurviveEnablingWidthsAndPillEvenWithOnlyTheLiteral() {
        val trial = StripTrial { false }
        trial.start(StripFeature.ROLES.bit)
        trial.start(StripFeature.ROLES.bit or StripFeature.WIDTHS.bit or StripFeature.PILL.bit)
        val roles = trial.treatment and StripFeature.ROLES.bit != 0
        val row = slots("te", roles = roles, extras = 2)
        assertContentEquals(intArrayOf(0, -1, -1), row.indices)
        assertEquals(1, row.overflow)
        assertContentEquals(intArrayOf(2, 1, 3),
            slots("tst", "test", "tst", "toast", correcting = true, roles = roles, extras = 2).indices)
    }

    @Test
    fun fallbackRequiresEverydayQuotesAndNeverIndicatesAStaleCorrection() {
        fun eligible(typing: Boolean = true, obsolete: Boolean = false, candidate: Boolean = false,
                     correcting: Boolean = false, quote: Boolean = true, comparing: Boolean = false) =
            showStripRow(typing, obsolete, candidate, correcting, quote, comparing)
        assertTrue(eligible())
        assertTrue(eligible(typing = false, obsolete = true))
        assertFalse(eligible(typing = false))
        assertFalse(eligible(quote = false))
        assertFalse(eligible(comparing = true))
        assertFalse(eligible(obsolete = true, candidate = true, correcting = true))
        assertTrue(eligible(candidate = true, correcting = true, comparing = true))
    }

    @Test
    fun everydayRunsNeverPolluteComparisonCounters() {
        val trial = StripTrial { false }
        val all = StripFeature.entries.fold(0) { mask, feature -> mask or feature.bit }
        trial.start(all)
        trial.drawn(false)
        trial.drawn(false)
        assertEquals(0L, trial.counts.alwaysOnRuns(StripFeature.PILL))
        trial.pick(trial.drawn(true, revealEligible = true), true, 100)
        trial.nextKey(true, 110)
        trial.commit(true)
        trial.revert()
        trial.hit(1, true, true)
        for (feature in StripFeature.entries) {
            assertEquals(1L, trial.counts.alwaysOnRuns(feature))
            for (metric in StripMetric.entries) {
                assertEquals(0L, trial.count(feature, metric, false))
                assertEquals(0L, trial.count(feature, metric, true))
            }
        }
        trial.start(all, compare = true)
        assertEquals(0, trial.treatment)
        trial.drawn(true)
        trial.start(all)
        assertEquals(all, trial.treatment)
        trial.drawn(true)
        assertEquals(1L, trial.count(StripFeature.ROLES, StripMetric.RUNS, false))
        assertEquals(2L, trial.counts.alwaysOnRuns(StripFeature.ROLES))
    }

    @Test
    fun revealCountsOnlyEligibleRowsAndPlaysOncePerRun() {
        val feature = StripFeature.REVEAL
        for (animated in listOf(false, true)) {
            val trial = StripTrial { animated }
            trial.start(feature.bit, compare = true)
            assertFalse(trial.shouldReveal(false))
            assertEquals(0, trial.drawn(false, revealEligible = false))
            assertEquals(animated, trial.shouldReveal(true))
            trial.drawn(false, revealEligible = true)
            trial.edit()
            assertFalse(trial.shouldReveal(true))
            trial.pick(trial.drawn(true, revealEligible = true), false, 200)
            trial.nextKey(true, 400)
            assertEquals(1L, trial.count(feature, StripMetric.RUNS, animated))
            assertEquals(1L, trial.count(feature, StripMetric.PICKS, animated))
            assertEquals(1L, trial.count(feature, StripMetric.DELETES, animated))
            trial.interrupt()
            assertEquals(animated, trial.shouldReveal(true))
            trial.finish()
            assertFalse(trial.shouldReveal(true))
        }
    }

    @Test
    fun newStripCountersDoNotOverlapPublishedIndices() {
        val counts = StripCounts()
        assertEquals(65, counts.base(StripFeature.PILL, true))
        assertEquals(78, counts.dailyIndex(StripFeature.ROLES))
        assertEquals(80, counts.dailyIndex(StripFeature.PILL))
        val indices = mutableSetOf<Int>()
        for (feature in StripFeature.entries) {
            assertTrue(indices.add(counts.dailyIndex(feature)))
            for (on in listOf(false, true)) for (metric in StripMetric.entries)
                assertTrue(indices.add(counts.base(feature, on) + metric.ordinal))
        }
        assertEquals(counts.values.indices.toSet(), indices)
    }

    @Test
    fun assignmentIsIndependentAndStableAcrossRestarts() {
        val tosses = listOf(true, false, false, true).iterator()
        val trial = StripTrial { tosses.next() }
        val mask = StripFeature.ROLES.bit or StripFeature.WIDTHS.bit
        trial.start(mask, compare = true)
        trial.drawn(false)
        trial.start(mask, compare = true)
        trial.drawn(false)
        assertEquals(StripFeature.ROLES.bit, trial.treatment)
        assertEquals(1L, trial.count(StripFeature.ROLES, StripMetric.RUNS))
        assertEquals(1L, trial.count(StripFeature.WIDTHS, StripMetric.RUNS, false))
        trial.interrupt()
        trial.start(mask, compare = true)
        trial.drawn(false)
        assertEquals(1L, trial.count(StripFeature.ROLES, StripMetric.FIELDS))
        assertEquals(2L, trial.count(StripFeature.ROLES, StripMetric.RUNS))
        trial.finish()
        trial.start(mask, compare = true)
        assertEquals(StripFeature.WIDTHS.bit, trial.treatment)
    }

    @Test
    fun quickDeleteIsOnlyTheNextKeyInTheSameSession() {
        val feature = StripFeature.ROLES
        val trial = StripTrial { true }
        trial.start(feature.bit, compare = true)
        fun pick() {
            trial.pick(trial.drawn(false), literal = true, now = 100)
            trial.commit(false)
        }
        pick()
        trial.nextKey(true, 1600)
        trial.nextKey(true, 1600)
        pick()
        trial.nextKey(true, 1601)
        pick()
        trial.nextKey(false, 101)
        trial.nextKey(true, 102)
        pick()
        trial.interrupt()
        trial.nextKey(true, 101)
        assertEquals(4L, trial.count(feature, StripMetric.PICKS))
        assertEquals(4L, trial.count(feature, StripMetric.LITERALS))
        assertEquals(1L, trial.count(feature, StripMetric.DELETES))
    }

    @Test
    fun pillCountsOnlyDrawnPendingCorrectionsInBothArms() {
        for (on in listOf(false, true)) {
            val feature = StripFeature.PILL
            val trial = StripTrial { on }
            trial.start(feature.bit, compare = true)
            assertEquals(0, trial.drawn(false))
            trial.commit(true)
            trial.revert()
            trial.drawn(true)
            trial.drawn(true)
            trial.commit(true)
            trial.revert()
            trial.revert()
            trial.drawn(true)
            trial.edit()
            trial.commit(true)
            trial.revert()
            assertEquals(2L, trial.count(feature, StripMetric.RUNS, on))
            assertEquals(1L, trial.count(feature, StripMetric.CORRECTIONS, on))
            assertEquals(1L, trial.count(feature, StripMetric.REVERTS, on))
        }
    }

    @Test
    fun prefixHitsAreSeparateFromPillOutcomes() {
        val trial = StripTrial { true }
        trial.start(StripFeature.ROLES.bit or StripFeature.PILL.bit, compare = true)
        trial.drawn(true)
        trial.hit(1, center = false, any = true)
        trial.hit(2, center = true, any = true)
        assertEquals(0L, trial.count(StripFeature.ROLES, StripMetric.CENTER_ONE))
        assertEquals(1L, trial.count(StripFeature.ROLES, StripMetric.ANY_ONE))
        assertEquals(1L, trial.count(StripFeature.ROLES, StripMetric.CENTER_TWO))
        assertEquals(0L, trial.count(StripFeature.PILL, StripMetric.PREFIX_TWO))
    }
}
