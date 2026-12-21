/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Adapted from MetroWin-Keyboard Calibrator.kt & LiveCalibrator.kt for Chinese Pinyin & QWERTY touch correction.
 */
package org.fcitx.fcitx5.android.input.wp

import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

data class KeyBox(
    val ch: Char,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f

    fun contains(x: Float, y: Float): Boolean = x in left..right && y in top..bottom

    fun distanceSq(x: Float, y: Float): Float {
        val dx = when {
            x < left -> left - x
            x > right -> x - right
            else -> 0f
        }
        val dy = when {
            y < top -> top - y
            y > bottom -> y - bottom
            else -> 0f
        }
        return dx * dx + dy * dy
    }
}

object TouchBias {
    fun features(x: Float, y: Float, w: Int, h: Int, n: Int): DoubleArray {
        val u = x.toDouble() / w - 0.5
        val v = y.toDouble() / h - 0.5
        return if (n == 3) {
            doubleArrayOf(1.0, u, v)
        } else {
            doubleArrayOf(1.0, u, v, 4 * u * u, 4 * u * v, 4 * v * v)
        }
    }

    fun correct(
        x: Float,
        y: Float,
        w: Int,
        h: Int,
        refW: Float,
        refH: Float,
        c: DoubleArray?
    ): Pair<Float, Float> {
        if (c == null || w <= 0 || h <= 0) return x to y
        val n = c.size / 2
        if (n != 3 && n != 6) return x to y
        val f = features(x, y, w, h, n)
        var ox = 0.0
        var oy = 0.0
        for (i in 0 until n) {
            ox += c[i] * f[i]
            oy += c[n + i] * f[i]
        }
        val cx = (x - ox.coerceIn(-0.5, 0.5) * refW).toFloat()
        val cy = (y - oy.coerceIn(-0.5, 0.5) * refH).toFloat()
        return cx to cy
    }

    fun encode(c: DoubleArray?): String = c?.joinToString(",") ?: ""

    fun decode(s: String): DoubleArray? =
        s.split(',')
            .mapNotNull { it.trim().toDoubleOrNull() }
            .takeIf { it.size == 6 || it.size == 12 }
            ?.toDoubleArray()
}

object HitAreas {
    fun score(x: Float, y: Float, cx: Float, cy: Float, w: Float, h: Float, adj: FloatArray?): Float {
        val dx = adj?.get(0) ?: 0f
        val dy = adj?.get(1) ?: 0f
        val scale = adj?.get(2) ?: 1f
        return hypot((x - cx) / w - dx, (y - cy) / h - dy) / scale
    }
}

data class CalibrationPrompt(val zhHint: String, val pinyin: String)

data class CalibrationResult(
    val bias: DoubleArray?,
    val missBefore: Double,
    val missAfter: Double,
    val meanDxPx: Double,
    val meanDyPx: Double,
    val samples: Int,
    val errBeforePx: Double,
    val errAfterPx: Double
)

class GuidedTouchCalibrator(
    private val prompts: List<CalibrationPrompt> = if (WpL10n.isChinese()) DefaultPrompts else EnglishPrompts
) {
    private class Sample(val ch: Char, val dx: Float, val dy: Float)
    private class Pt(val key: KeyBox, val x: Float, val y: Float)

    private val samples = ArrayList<Sample>()
    private var keys: List<KeyBox> = emptyList()
    private var w = 0
    private var h = 0
    private var promptIdx = 0
    private var charIdx = 0

    var taps = 0
        private set
    var misses = 0
        private set

    @Volatile
    var liveBias: DoubleArray? = null

    val promptCount get() = prompts.size
    val promptNumber get() = minOf(promptIdx + 1, prompts.size)
    val sampleCount get() = samples.size
    val done get() = promptIdx >= prompts.size
    val currentPrompt get() = prompts.getOrElse(promptIdx) { CalibrationPrompt("", "") }
    val position get() = charIdx
    val canFinish get() = samples.size >= MIN_SAMPLES

    fun tap(rawX: Float, rawY: Float, layoutKeys: List<KeyBox>, boardW: Int, boardH: Int, hitChar: Char?): Boolean {
        if (done) return false
        this.keys = layoutKeys
        this.w = boardW
        this.h = boardH

        val targetStr = currentPrompt.pinyin
        while (!done && charIdx < targetStr.length && targetStr[charIdx] == ' ') {
            advance()
        }
        if (done) return false

        val expected = currentPrompt.pinyin[charIdx].lowercaseChar()
        val meant = layoutKeys.firstOrNull { it.ch == expected } ?: run {
            advance()
            return true
        }

        if (hypot((rawX - meant.centerX) / meant.width, (rawY - meant.centerY) / meant.height) <= MAX_AIM_ERROR) {
            samples += Sample(meant.ch, rawX - meant.centerX, rawY - meant.centerY)
            taps++
            if (hitChar != expected) misses++
        }

        val matched = hitChar == expected
        if (matched) {
            advance()
            // Skip spaces automatically so the user flows smoothly through pinyin letters
            while (!done && charIdx < currentPrompt.pinyin.length && currentPrompt.pinyin[charIdx] == ' ') {
                advance()
            }
            if (samples.size >= 25 && (charIdx == 0 || samples.size % 18 == 0)) {
                liveBias = fit(min = 25)?.bias
            }
        }
        return matched
    }

    private fun advance() {
        val len = currentPrompt.pinyin.length
        if (++charIdx >= len) {
            promptIdx++
            charIdx = 0
        }
    }

    fun fit(min: Int = MIN_SAMPLES): CalibrationResult? {
        val ref = keys.firstOrNull() ?: return null
        val pts = samples.mapNotNull { s ->
            keys.firstOrNull { it.ch == s.ch }?.let { Pt(it, it.centerX + s.dx, it.centerY + s.dy) }
        }
        if (pts.size < min) return null

        val err = DoubleArray(3)
        val miss = IntArray(3)
        for (f in 0 until FOLDS) {
            val train = pts.filterIndexed { i, _ -> i % FOLDS != f }
            val test = pts.filterIndexed { i, _ -> i % FOLDS == f }
            for (m in 0..2) {
                val c = if (m == 0) null else solve(train, ref, if (m == 1) 3 else 6)
                err[m] += distanceOf(test, c, ref)
                miss[m] += missesOf(test, c, ref)
            }
        }
        val best = if (err[2] < err[1] * CURVE_GAIN) 2 else 1
        val model = if (err[best] < err[0] * MIN_GAIN) best else 0
        val bias = if (model == 0) null else solve(pts, ref, if (model == 1) 3 else 6)

        val n = pts.size.toDouble()
        return CalibrationResult(
            bias = bias,
            missBefore = miss[0] / n,
            missAfter = miss[model] / n,
            meanDxPx = pts.sumOf { (it.x - it.key.centerX).toDouble() } / n,
            meanDyPx = pts.sumOf { (it.y - it.key.centerY).toDouble() } / n,
            samples = pts.size,
            errBeforePx = err[0] / n,
            errAfterPx = err[model] / n
        )
    }

    private fun distanceOf(list: List<Pt>, c: DoubleArray?, ref: KeyBox): Double = list.sumOf { p ->
        val (px, py) = TouchBias.correct(p.x, p.y, w, h, ref.width, ref.height, c)
        hypot((px - p.key.centerX).toDouble(), (py - p.key.centerY).toDouble())
    }

    private fun nearest(x: Float, y: Float): KeyBox? {
        var best: KeyBox? = null
        var bestD = Float.MAX_VALUE
        for (k in keys) {
            val d = k.distanceSq(x, y)
            if (d == 0f) return k
            if (d < bestD) {
                bestD = d
                best = k
            }
        }
        return best
    }

    private fun missesOf(list: List<Pt>, c: DoubleArray?, ref: KeyBox): Int = list.count { p ->
        val (px, py) = TouchBias.correct(p.x, p.y, w, h, ref.width, ref.height, c)
        nearest(px, py)?.ch != p.key.ch
    }

    private fun solve(list: List<Pt>, ref: KeyBox, n: Int): DoubleArray {
        val wts = DoubleArray(list.size) { 1.0 }
        var c = DoubleArray(2 * n)
        repeat(ROUNDS) {
            val a = Array(n) { DoubleArray(n) }
            val bx = DoubleArray(n)
            val by = DoubleArray(n)
            list.forEachIndexed { k, p ->
                val f = TouchBias.features(p.x, p.y, w, h, n)
                val ex = (p.x - p.key.centerX) / ref.width.toDouble()
                val ey = (p.y - p.key.centerY) / ref.height.toDouble()
                for (i in 0 until n) {
                    for (j in 0 until n) a[i][j] += wts[k] * f[i] * f[j]
                    bx[i] += wts[k] * f[i] * ex
                    by[i] += wts[k] * f[i] * ey
                }
            }
            val lambda = SHRINK * list.size
            for (i in 1 until n) a[i][i] += lambda
            c = gauss(a, bx, n) + gauss(a, by, n)
            list.forEachIndexed { k, p ->
                val f = TouchBias.features(p.x, p.y, w, h, n)
                var px = 0.0
                var py = 0.0
                for (i in 0 until n) {
                    px += c[i] * f[i]
                    py += c[n + i] * f[i]
                }
                val r = hypot(
                    (p.x - p.key.centerX) / ref.width.toDouble() - px,
                    (p.y - p.key.centerY) / ref.height.toDouble() - py
                )
                wts[k] = if (r <= HUBER) 1.0 else HUBER / r
            }
        }
        return c
    }

    companion object {
        const val MIN_SAMPLES = 45
        private const val FOLDS = 5
        private const val ROUNDS = 3
        private const val HUBER = 0.3
        private const val MAX_AIM_ERROR = 1.5
        private const val SHRINK = 0.005
        private const val MIN_GAIN = 0.96
        private const val CURVE_GAIN = 0.97

        // 6 short Chinese pinyin sentences covering all 26 letters (a-z) naturally
        val DefaultPrompts = listOf(
            CalibrationPrompt("这个小红点真好用", "zhege xiaohongdian zhen haoyong"),
            CalibrationPrompt("微软手机经典手感", "weiruan shouji jingdian shougan"),
            CalibrationPrompt("全拼双拼快速切换", "quanpin shuangpin kuaisu qiehuan"),
            CalibrationPrompt("剪贴板和自定义短语", "jiantieban he zidingyi duanyu"),
            CalibrationPrompt("风吹草低见牛羊", "fengchui caodi jian niuyang"),
            CalibrationPrompt("键盘落点自动校准", "jianpan luodian zidong jiaozhun")
        )

        // 6 natural English sentences covering all 26 letters (a-z) for English locale users
        val EnglishPrompts = listOf(
            CalibrationPrompt("Quick calibration sentence 1", "the quick brown fox jumps over"),
            CalibrationPrompt("Quick calibration sentence 2", "pack my box with five dozen"),
            CalibrationPrompt("Quick calibration sentence 3", "bright vixens jump dozy fowl"),
            CalibrationPrompt("Quick calibration sentence 4", "waltz bad nymph for quick jigs"),
            CalibrationPrompt("Quick calibration sentence 5", "metro keyboard touch tuning"),
            CalibrationPrompt("Quick calibration sentence 6", "natural thumb typing accuracy")
        )

        internal fun gauss(a: Array<DoubleArray>, b: DoubleArray, n: Int): DoubleArray {
            val m = Array(n) { i -> DoubleArray(n + 1) { j -> if (j < n) a[i][j] else b[i] } }
            for (c in 0 until n) {
                val p = (c until n).maxByOrNull { abs(m[it][c]) }!!
                val t = m[c]
                m[c] = m[p]
                m[p] = t
                if (abs(m[c][c]) < 1e-12) return DoubleArray(n)
                for (r in 0 until n) {
                    if (r != c) {
                        val f = m[r][c] / m[c][c]
                        for (j in c..n) m[r][j] -= f * m[c][j]
                    }
                }
            }
            return DoubleArray(n) { m[it][n] / m[it][it] }
        }
    }
}

class LiveTap(
    val x: Float,
    val y: Float,
    val w: Int,
    val h: Int,
    val refW: Float,
    val refH: Float,
    val hit: Char,
    val hitX: Float,
    val hitY: Float,
    val timeMs: Long
)

class LiveTouchCalibrator(private val base: DoubleArray?, val geometry: String) {
    private class Obs(val f: DoubleArray, val ex: Double, val ey: Double)
    private class KeyStat {
        var w = 0.0
        var rx = 0.0
        var ry = 0.0
        var miss = 0.0
    }

    private val n = if (base != null && base.size == 12) 6 else 3
    private val c0 = base?.takeIf { it.size == 2 * n } ?: DoubleArray(2 * n)
    private var coef = c0.copyOf()
    private val a = Array(n) { DoubleArray(n) }
    private val bx = DoubleArray(n)
    private val by = DoubleArray(n)
    private val holdout = ArrayDeque<Obs>()
    private var seen = 0
    private var sinceUpdate = 0
    private var rejects = 0

    private val keys = HashMap<Char, KeyStat>()
    private var exported: Map<Char, FloatArray>? = null

    private var driftX = 0.0
    private var driftY = 0.0
    private var fastLeft = 0

    private var epochKeys = 0
    private var epochDeletes = 0
    private var epochDrift = false
    private var lastRate = -1.0
    private var epochStart = c0.copyOf()
    private var frozen = 0

    var samples = 0
        private set
    var updates = 0
        private set
    var rollbacks = 0
        private set

    val bias: DoubleArray? get() = coef.takeIf { c -> c.any { it != 0.0 } }?.copyOf()
    val baseKey: String get() = TouchBias.encode(base)

    fun add(tap: LiveTap, meant: Char, meantX: Float, meantY: Float, weight: Double): Boolean {
        val ex = (tap.x - meantX) / tap.refW.toDouble()
        val ey = (tap.y - meantY) / tap.refH.toDouble()
        if (hypot(ex, ey) > MAX_AIM_ERROR || tap.w <= 0 || tap.h <= 0) return false
        val f = TouchBias.features(tap.x, tap.y, tap.w, tap.h, n)
        samples++
        if (frozen > 0) frozen--
        val rx = ex - offset(f, 0).coerceIn(-0.5, 0.5)
        val ry = ey - offset(f, n).coerceIn(-0.5, 0.5)

        driftX += (rx - driftX) / DRIFT_N
        driftY += (ry - driftY) / DRIFT_N
        if (samples >= DRIFT_MIN && frozen == 0 && hypot(driftX, driftY) > DRIFT_AT) {
            fastLeft = FAST_LEN
            epochDrift = true
        } else if (fastLeft > 0) {
            fastLeft--
        }

        val ks = keys.getOrPut(meant) { KeyStat() }
        ks.w = ks.w * KEY_DECAY + weight
        ks.rx = ks.rx * KEY_DECAY + weight * rx.coerceIn(-0.5, 0.5)
        ks.ry = ks.ry * KEY_DECAY + weight * ry.coerceIn(-0.5, 0.5)
        ks.miss = ks.miss * KEY_DECAY + (if (tap.hit != meant) weight else 0.0)

        if (++seen % HOLD_EVERY == 0) {
            holdout.addLast(Obs(f, ex, ey))
            if (holdout.size > HOLD_MAX) holdout.removeFirst()
            return false
        }
        val r = hypot(ex - offset(f, 0), ey - offset(f, n))
        val wgt = weight * (if (r <= HUBER) 1.0 else HUBER / r)
        for (i in 0 until n) {
            for (j in 0 until n) a[i][j] = a[i][j] * DECAY + wgt * f[i] * f[j]
            bx[i] = bx[i] * DECAY + wgt * f[i] * ex
            by[i] = by[i] * DECAY + wgt * f[i] * ey
        }

        if (++sinceUpdate < (if (rejects >= QUIET_AFTER && fastLeft == 0) EVERY_QUIET else EVERY)) return false
        sinceUpdate = 0
        val moved = frozen == 0 && update()
        val adj = keyAdjust()
        val adjChanged = !same(adj, exported)
        if (adjChanged) exported = adj
        return moved || adjChanged
    }

    fun noteKey(): Boolean {
        if (++epochKeys < EPOCH) return false
        val rate = epochDeletes.toDouble() / epochKeys
        var back = false
        val moved = !coef.contentEquals(epochStart)
        if (moved && !epochDrift && lastRate >= 0 && epochDeletes >= MIN_DELETES &&
            rate > lastRate * WORSE && rate - lastRate >= WORSE_ABS
        ) {
            coef = epochStart.copyOf()
            frozen = FREEZE
            rollbacks++
            back = true
            rejects = 0
            fastLeft = 0
        } else {
            lastRate = if (lastRate < 0) rate else if (moved) rate else (lastRate + rate) / 2
        }
        epochKeys = 0
        epochDeletes = 0
        epochDrift = false
        epochStart = coef.copyOf()
        return back
    }

    fun noteDelete() {
        epochDeletes++
    }

    private fun offset(f: DoubleArray, from: Int): Double {
        var s = 0.0
        for (i in 0 until n) s += coef[from + i] * f[i]
        return s
    }

    private fun error(c: DoubleArray): Double {
        if (holdout.isEmpty()) return 0.0
        var sum = 0.0
        for (o in holdout) {
            var px = 0.0
            var py = 0.0
            for (i in 0 until n) {
                px += c[i] * o.f[i]
                py += c[n + i] * o.f[i]
            }
            sum += hypot(o.ex - px.coerceIn(-0.5, 0.5), o.ey - py.coerceIn(-0.5, 0.5))
        }
        return sum / holdout.size
    }

    private fun update(): Boolean {
        if (holdout.size < MIN_HOLD) return false
        val pullSlope = PULL_SLOPE + SLOPE_SHRINK * a[0][0]
        val m = Array(n) { i -> a[i].copyOf().also { it[i] += if (i == 0) PULL_OFFSET else pullSlope } }
        val x = GuidedTouchCalibrator.gauss(
            m,
            DoubleArray(n) { bx[it] + (if (it == 0) PULL_OFFSET else pullSlope) * c0[it] },
            n
        )
        val y = GuidedTouchCalibrator.gauss(
            m,
            DoubleArray(n) { by[it] + (if (it == 0) PULL_OFFSET else pullSlope) * c0[n + it] },
            n
        )
        val fit = x + y
        val fast = fastLeft > 0
        val alpha = if (fast) ALPHA_FAST else ALPHA
        val grow = if (fast) 2.0 else 1.0
        val next = DoubleArray(2 * n) { i ->
            val k = i % n
            val cap = grow * (if (k == 0) STEP_OFFSET else STEP_SLOPE)
            val step = (alpha * (fit[i] - coef[i])).coerceIn(-cap, cap)
            val lim = if (k == 0) LIMIT_OFFSET else LIMIT_SLOPE
            (coef[i] + step).coerceIn(c0[i] - lim, c0[i] + lim)
        }
        if (error(next) >= error(coef) * MIN_GAIN) {
            rejects++
            return false
        }
        coef = next
        updates++
        rejects = 0
        return true
    }

    fun keyAdjust(): Map<Char, FloatArray>? {
        var tw = 0.0
        var tm = 0.0
        for (s in keys.values) {
            tw += s.w
            tm += s.miss
        }
        val avg = if (tw > 0) tm / tw else 0.0
        val out = HashMap<Char, FloatArray>()
        for ((c, s) in keys) {
            if (s.w < MIN_KEY) continue
            val shrink = s.w / (s.w + KEY_PULL)
            val dx = (shrink * s.rx / s.w).coerceIn(-KEY_LIMIT, KEY_LIMIT).toFloat()
            val dy = (shrink * s.ry / s.w).coerceIn(-KEY_LIMIT, KEY_LIMIT).toFloat()
            val scale = (1 + SCALE_GAIN * (s.miss / s.w - avg)).coerceIn(0.9, 1.15).toFloat()
            if (abs(dx) < 0.01f && abs(dy) < 0.01f && abs(scale - 1f) < 0.01f) continue
            out[c] = floatArrayOf(dx, dy, scale)
        }
        return out.takeIf { it.isNotEmpty() }
    }

    private fun same(x: Map<Char, FloatArray>?, y: Map<Char, FloatArray>?): Boolean {
        if (x == null || y == null) return x == null && y == null
        if (x.keys != y.keys) return false
        return x.all { (c, v) -> v.indices.all { abs(v[it] - y[c]!![it]) < 0.01f } }
    }

    fun encode(): String = buildString {
        append(VERSION).append('|').append(geometry).append('|').append(samples).append('|').append(updates)
            .append('|').append(baseKey)
        for (part in listOf(coef, a.flatMap { it.asList() }.toDoubleArray(), bx, by)) {
            append('|').append(part.joinToString(",") { it.toString() })
        }
        append('|').append(keys.entries.joinToString(";") { (c, s) -> "${c.code}:${s.w}:${s.rx}:${s.ry}:${s.miss}" })
    }

    companion object {
        private const val VERSION = "1"
        private const val DECAY = 0.998
        private const val KEY_DECAY = 0.995
        // Faster initial adaptation so daily typing feels calibrated sooner while keeping rollback safety
        private const val EVERY = 25
        private const val EVERY_QUIET = 140
        private const val QUIET_AFTER = 5
        private const val HOLD_EVERY = 5
        private const val HOLD_MAX = 120
        private const val MIN_HOLD = 12
        private const val HUBER = 0.3
        private const val MAX_AIM_ERROR = 1.5
        private const val ALPHA = 0.3
        private const val ALPHA_FAST = 0.6
        private const val STEP_OFFSET = 0.03
        private const val STEP_SLOPE = 0.06
        private const val LIMIT_OFFSET = 0.35
        private const val LIMIT_SLOPE = 0.7
        private const val PULL_OFFSET = 4.0
        private const val PULL_SLOPE = 8.0
        private const val SLOPE_SHRINK = 0.06
        private const val MIN_GAIN = 0.998
        private const val DRIFT_N = 60.0
        private const val DRIFT_MIN = 100
        private const val DRIFT_AT = 0.12
        private const val FAST_LEN = 100
        private const val MIN_KEY = 12.0
        private const val KEY_PULL = 12.0
        private const val KEY_LIMIT = 0.2
        private const val SCALE_GAIN = 0.5
        private const val EPOCH = 600
        private const val MIN_DELETES = 20
        private const val WORSE = 1.3
        private const val WORSE_ABS = 0.03
        private const val FREEZE = 1500

        fun decode(s: String, base: DoubleArray?, geometry: String): LiveTouchCalibrator? = runCatching {
            val p = s.split('|')
            if (p.size != 10 || p[0] != VERSION || p[1] != geometry || p[4] != TouchBias.encode(base)) return null
            val m = LiveTouchCalibrator(base, geometry)
            fun nums(t: String) = t.split(',').map { it.toDouble() }
            val c = nums(p[5])
            val aa = nums(p[6])
            val x = nums(p[7])
            val y = nums(p[8])
            if (c.size != 2 * m.n || aa.size != m.n * m.n || x.size != m.n || y.size != m.n) return null
            c.forEachIndexed { i, v -> m.coef[i] = v }
            for (i in 0 until m.n) {
                for (j in 0 until m.n) m.a[i][j] = aa[i * m.n + j]
                m.bx[i] = x[i]
                m.by[i] = y[i]
            }
            if (p[9].isNotEmpty()) {
                for (e in p[9].split(';')) {
                    val q = e.split(':')
                    m.keys[q[0].toInt().toChar()] = KeyStat().also { k ->
                        k.w = q[1].toDouble()
                        k.rx = q[2].toDouble()
                        k.ry = q[3].toDouble()
                        k.miss = q[4].toDouble()
                    }
                }
            }
            m.samples = p[2].toInt()
            m.updates = p[3].toInt()
            m.epochStart = m.coef.copyOf()
            m.exported = m.keyAdjust()
            m
        }.getOrNull()
    }
}

object TouchCalibrationManager {

    private var baseBias: DoubleArray? = null
    private var live: LiveTouchCalibrator? = null
    private var loaded = false

    private var pendingTap: LiveTap? = null
    private var deletedTap: LiveTap? = null
    private var deletedAtMs: Long = 0L

    @Synchronized
    private fun ensureLoaded(geometry: String) {
        val internal = AppPrefs.getInstance().internal
        if (!loaded) {
            baseBias = TouchBias.decode(internal.wpTouchBias.getValue())
            loaded = true
        }
        val cur = live
        if (cur == null || cur.geometry != geometry || cur.baseKey != TouchBias.encode(baseBias)) {
            val saved = internal.wpLiveCalibration.getValue()
            live = LiveTouchCalibrator.decode(saved, baseBias, geometry)
                ?: LiveTouchCalibrator(baseBias, geometry)
        }
    }

    @Synchronized
    fun activeBias(geometry: String): DoubleArray? {
        ensureLoaded(geometry)
        return live?.bias ?: baseBias
    }

    @Synchronized
    fun activeKeyAdjust(geometry: String): Map<Char, FloatArray>? {
        ensureLoaded(geometry)
        return live?.keyAdjust()
    }

    @Synchronized
    fun saveGuidedBias(bias: DoubleArray?) {
        baseBias = bias?.copyOf()
        loaded = true
        live = null
        val internal = AppPrefs.getInstance().internal
        internal.wpTouchBias.setValue(TouchBias.encode(baseBias))
        internal.wpLiveCalibration.setValue("")
    }

    @Synchronized
    fun resetAll() {
        baseBias = null
        loaded = true
        live = null
        pendingTap = null
        deletedTap = null
        val internal = AppPrefs.getInstance().internal
        internal.wpTouchBias.setValue("")
        internal.wpLiveCalibration.setValue("")
    }

    @Synchronized
    fun statusSummary(ctx: android.content.Context? = null): String {
        val internal = AppPrefs.getInstance().internal
        if (!loaded) {
            baseBias = TouchBias.decode(internal.wpTouchBias.getValue())
            loaded = true
        }
        val hasGuided = baseBias != null
        val samples = live?.samples ?: run {
            val raw = internal.wpLiveCalibration.getValue()
            raw.split('|').getOrNull(2)?.toIntOrNull() ?: 0
        }
        return when {
            hasGuided && samples > 0 -> WpL10n.t(
                ctx,
                "已引导校准 · 实时自适应 $samples 次",
                "Guided calibrated · $samples live adaptations"
            )
            hasGuided -> WpL10n.t(ctx, "已完成引导校准", "Guided calibration active")
            samples > 0 -> WpL10n.t(
                ctx,
                "实时自适应学习中 · $samples 次",
                "Live adapting · $samples samples"
            )
            else -> WpL10n.t(
                ctx,
                "可主动校准，当前未进行校准",
                "Optional manual calibration · Not calibrated yet"
            )
        }
    }

    /**
     * Resolves which letter key the touch at (rawX, rawY) meant, applying the learned
     * thumb-arc bias and per-key hit-area adjustments without shifting visual key positions.
     */
    fun resolveLetterKey(
        rawX: Float,
        rawY: Float,
        boardW: Int,
        boardH: Int,
        letterKeys: List<KeyBox>
    ): KeyBox? {
        if (letterKeys.isEmpty() || boardW <= 0 || boardH <= 0) return null
        val ref = letterKeys.first()
        val geometry = "${boardW}x${boardH}"
        val bias = activeBias(geometry)
        val adjMap = activeKeyAdjust(geometry)
        if (bias == null && adjMap == null) return null

        val (cx, cy) = TouchBias.correct(rawX, rawY, boardW, boardH, ref.width, ref.height, bias)

        // W10M LogProbDirectHit protection: if the raw tap landed squarely in the bullseye
        // of a letter key, give it a subtle stability bonus so correction never over-pulls a clean hit.
        var best: KeyBox? = null
        var bestScore = Float.MAX_VALUE
        for (k in letterKeys) {
            var s = HitAreas.score(cx, cy, k.centerX, k.centerY, k.width, k.height, adjMap?.get(k.ch))
            val rawDist = hypot((rawX - k.centerX) / k.width, (rawY - k.centerY) / k.height)
            if (rawDist <= 0.26f) {
                s *= 0.88f
            }
            if (s < bestScore) {
                bestScore = s
                best = k
            }
        }
        // Only override when the corrected point is genuinely close to a letter key
        return if (best != null && bestScore <= 0.85f) best else null
    }

    @Synchronized
    fun recordLetterTap(
        rawX: Float,
        rawY: Float,
        boardW: Int,
        boardH: Int,
        hitKey: KeyBox,
        allLetterKeys: List<KeyBox>
    ) {
        if (!AppPrefs.getInstance().keyboard.wpTouchCalibration.getValue()) return
        if (boardW <= 0 || boardH <= 0) return
        val now = System.currentTimeMillis()
        val geometry = "${boardW}x${boardH}"
        ensureLoaded(geometry)
        val model = live ?: return
        var dirty = false

        // 1. If the previous tap was deleted right before this one, and this key is a neighbor,
        //    the deleted tap was very likely a finger miss aiming for this key!
        val prevDel = deletedTap
        if (prevDel != null && now - deletedAtMs <= 1800L && prevDel.hit != hitKey.ch) {
            val dist = hypot(
                (hitKey.centerX - prevDel.hitX) / hitKey.width,
                (hitKey.centerY - prevDel.hitY) / hitKey.height
            )
            if (dist <= 1.65f) {
                if (model.add(prevDel, hitKey.ch, hitKey.centerX, hitKey.centerY, weight = 1.6)) {
                    dirty = true
                }
            }
            deletedTap = null
        } else {
            deletedTap = null
        }

        // 2. Previous uninterrupted tap counts as a confirmed hit
        val prev = pendingTap
        if (prev != null && now - prev.timeMs <= 4000L) {
            val prevBox = allLetterKeys.firstOrNull { it.ch == prev.hit }
            if (prevBox != null) {
                if (model.add(prev, prev.hit, prevBox.centerX, prevBox.centerY, weight = 0.7)) {
                    dirty = true
                }
            }
        }

        if (model.noteKey()) dirty = true

        pendingTap = LiveTap(
            x = rawX,
            y = rawY,
            w = boardW,
            h = boardH,
            refW = hitKey.width,
            refH = hitKey.height,
            hit = hitKey.ch,
            hitX = hitKey.centerX,
            hitY = hitKey.centerY,
            timeMs = now
        )

        if (dirty && now - lastLivePersistMs >= 5000L) {
            lastLivePersistMs = now
            AppPrefs.getInstance().internal.wpLiveCalibration.setValue(model.encode())
        }
    }

    private var lastLivePersistMs: Long = 0L

    @Synchronized
    fun recordBackspace() {
        if (!AppPrefs.getInstance().keyboard.wpTouchCalibration.getValue()) return
        val now = System.currentTimeMillis()
        val prev = pendingTap
        if (prev != null && now - prev.timeMs <= 2000L) {
            deletedTap = prev
            deletedAtMs = now
            live?.noteDelete()
        }
        pendingTap = null
    }
}
