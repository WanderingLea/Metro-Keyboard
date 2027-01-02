// SPDX-License-Identifier: GPL-3.0-or-later
package org.fcitx.fcitx5.android

import org.fcitx.fcitx5.android.plugin.AddonRuntime.Ranking
import org.junit.Assert.assertEquals
import org.junit.Test

class AddonRankingTest {
    private val counts = linkedMapOf("never" to 0L, "old" to 2L, "popular" to 9L, "new" to 2L)
    private fun rank(rule: Ranking) = rule.apply(counts.keys.toList(), listOf("new", "old"), { it }, counts::getValue)

    @Test fun countThenRecency() = assertEquals(listOf("popular", "new", "old"), rank(Ranking()))
    @Test fun recentFirst() = assertEquals(listOf("new", "old"), rank(Ranking(recentFirst = true, limit = 2)))
    @Test fun minimumBeforeLimit() = assertEquals(listOf("popular"), rank(Ranking(3, true, 1)))
}
