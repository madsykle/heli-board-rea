// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import kotlin.random.Random

// Index zero is the decoder leader even with a floating preview or a capitalisation correction.
internal fun glideSlots(size: Int) = StripSlots(
    intArrayOf(if (size > 1) 1 else -1, if (size > 0) 0 else -1, if (size > 2) 2 else -1),
    minOf(3, size),
)

internal enum class GlideFeature(val key: String) {
    TRAIL("labs_glide_grey"), CENTER("labs_glide_center");
    val bit get() = 1 shl ordinal
}

internal enum class GlideArm { DAILY, OFF, ON }
internal enum class GlideMetric { STARTS, CANCELS, FINISHED, LIVE, CENTERED, DELETES, TRAILS }

internal class GlideCounts(val values: LongArray =
    LongArray(GlideFeature.entries.size * GlideArm.entries.size * GlideMetric.entries.size)) {
    private fun index(feature: GlideFeature, arm: GlideArm, metric: GlideMetric) =
        (feature.ordinal * GlideArm.entries.size + arm.ordinal) * GlideMetric.entries.size + metric.ordinal

    fun add(feature: GlideFeature, arm: GlideArm, metric: GlideMetric) {
        values[index(feature, arm, metric)]++
    }
    operator fun get(feature: GlideFeature, arm: GlideArm, metric: GlideMetric) =
        values[index(feature, arm, metric)]
}

// Only flags, sequence numbers, times and integer totals span callbacks.
internal class GlideTrial(private val toss: () -> Boolean = { Random.nextBoolean() }) {
    val counts = GlideCounts()
    private var enabled = 0
    private var applied = 0
    private var compare = false
    private var sequence: Int? = null
    private var live = false
    private var centered = false
    private var trail = false
    private var liftedAt: Long? = null
    var dirty = false
        private set

    fun field(mask: Int, comparing: Boolean, restarting: Boolean) {
        interrupt()
        if (restarting && enabled == mask && compare == comparing) return
        enabled = mask
        compare = comparing
        applied = 0
        for (feature in GlideFeature.entries) {
            if (mask and feature.bit != 0 && (!compare || toss())) applied = applied or feature.bit
        }
    }

    fun enabled(feature: GlideFeature) = enabled and feature.bit != 0
    fun applied(feature: GlideFeature) = applied and feature.bit != 0
    fun saved() { dirty = false }

    private fun count(metric: GlideMetric) {
        for (feature in GlideFeature.entries) {
            if (!enabled(feature)) continue
            val arm = if (!compare) GlideArm.DAILY else if (applied(feature)) GlideArm.ON else GlideArm.OFF
            counts.add(feature, arm, metric)
            dirty = true
        }
    }

    fun start(id: Int) {
        interrupt()
        if (enabled == 0) return
        sequence = id
        live = false
        centered = false
        trail = false
        count(GlideMetric.STARTS)
    }

    fun update(id: Int, fresh: Boolean, updateBatch: Boolean, obsolete: Boolean, tail: Boolean): Boolean {
        if (sequence != id || !fresh || !updateBatch || obsolete || tail) return false
        live = true
        return enabled(GlideFeature.CENTER)
    }

    fun drewCenter(id: Int) {
        if (sequence == id && live) centered = true
    }

    fun drewTrail() {
        if (sequence != null && !trail) {
            trail = true
            count(GlideMetric.TRAILS)
        }
    }

    fun end(now: Long) {
        if (sequence == null) return
        sequence = null
        count(GlideMetric.FINISHED)
        if (live) count(GlideMetric.LIVE)
        if (centered) count(GlideMetric.CENTERED)
        liftedAt = now
    }

    fun nextKey(delete: Boolean, now: Long) {
        val time = liftedAt ?: return
        liftedAt = null
        if (delete && now - time in 0L..1500L) count(GlideMetric.DELETES)
    }

    fun interrupt() {
        if (sequence != null) count(GlideMetric.CANCELS)
        sequence = null
        liftedAt = null
    }
}
