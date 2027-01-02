// SPDX-License-Identifier: GPL-3.0-or-later
package org.fcitx.fcitx5.android.plugin

import org.json.JSONArray
import org.json.JSONObject

/** Stable, versioned host components. No class names, paths or executable code from a package. */
data class AddonRuntime(
    val columns: Int? = null,
    val reorder: Boolean = false,
    val editableGroups: Boolean = false,
    val pages: List<Page> = emptyList(),
    val preview: Preview? = null,
    val ranking: Ranking = Ranking()
) {
    data class Page(val id: String, val label: String, val actions: List<String>)
    data class Preview(val tap: String, val buttons: List<String>)
    data class Ranking(val minimum: Int = 1, val recentFirst: Boolean = false, val limit: Int = Int.MAX_VALUE) {
        fun <T> apply(items: List<T>, recent: List<String>, id: (T) -> String, count: (T) -> Long): List<T> {
            val position = recent.withIndex().associate { it.value to it.index }
            val frequency = compareByDescending<T> { count(it) }
            val time = compareBy<T> { position[id(it)] ?: Int.MAX_VALUE }
            val order = if (recentFirst) time.then(frequency) else frequency.then(time)
            return items.filter { count(it) >= minimum }.sortedWith(order).take(limit)
        }
    }

    companion object {
        val legacyPicker = AddonRuntime(reorder = true, editableGroups = true,
            preview = Preview("share", listOf("front", "group", "delete")))

        private fun JSONObject.only(vararg names: String) {
            keys().forEach { require(it in names) { "Unsupported runtime property: $it" } }
        }

        private fun JSONObject.number(key: String, range: IntRange, fallback: Int): Int {
            if (!has(key)) return fallback
            val value = get(key)
            require(value is Int && value in range) { "Invalid $key" }
            return value
        }

        private fun JSONObject.flag(key: String) = !has(key) || get(key) == true
        private fun JSONArray.strings() = List(length()) { get(it) as String }.also {
            require(it.distinct().size == it.size) { "Duplicate reference" }
        }

        private fun JSONObject.identifier(): String = getString("id").also {
            require(it.matches(Regex("[a-z0-9][a-z0-9._-]{0,63}"))) { "Invalid id: $it" }
        }

        fun compile(obj: JSONObject): AddonRuntime {
            require(obj.get("format_version") == 3)
            obj.identifier()
            require(obj.getString("name").isNotBlank() && !obj.optBoolean("direct_execute"))
            val ui = obj.getJSONObject("runtime")
            val gallery = obj.getString("type") == "sticker_pack"
            val template = if (gallery) "metro.gallery@1" else "metro.actions@1"
            require(ui.getString("template") == template) { "Required template: $template" }
            val tabs = ui.getJSONObject("tabs")
            require(tabs.getString("use") == "metro.tabs@1") { "Unknown tabs component" }
            require(!tabs.has("reorder") || tabs.get("reorder") is Boolean)
            val reorder = tabs.flag("reorder")
            val columns = if (ui.has("columns")) ui.number("columns", 1..6, 2) else null
            if (!gallery) {
                require(obj.getString("type") == "action_panel" && !obj.has("library"))
                ui.only("template", "tabs", "columns")
                tabs.only("use", "reorder", "pages")
                val actions = obj.getJSONArray("actions")
                require(actions.length() in 1..512)
                val ids = List(actions.length()) { i ->
                    val action = actions.getJSONObject(i)
                    require(action.getString("label").isNotBlank())
                    when (action.getString("kind")) {
                        "template" -> require(action.getString("template").isNotEmpty())
                        "transform" -> require(action.getString("mode") in setOf("upper", "lower", "title",
                            "trim", "strip_spaces", "reverse", "full_to_half", "half_to_full", "wrap"))
                        else -> error("Unsupported action")
                    }
                    action.identifier()
                }.toSet()
                require(ids.size == actions.length())
                val list = tabs.getJSONArray("pages")
                require(list.length() in 1..64)
                val pages = List(list.length()) { i ->
                    val page = list.getJSONObject(i)
                    page.only("id", "label", "actions")
                    val label = page.getString("label")
                    val refs = page.getJSONArray("actions").strings()
                    require(label.isNotBlank() && label.length <= 48 && refs.isNotEmpty() && ids.containsAll(refs)) {
                        "Invalid label or action reference in page $i"
                    }
                    Page(page.identifier(), label, refs)
                }
                require(pages.distinctBy { it.id }.size == pages.size)
                return AddonRuntime(columns, reorder, pages = pages)
            }

            ui.only("template", "tabs", "columns", "groups", "preview", "frequent")
            tabs.only("use", "reorder")
            val lib = obj.getJSONObject("library")
            require(!lib.has("tab_style") && !lib.has("hold") && !obj.has("actions"))
            val sources = lib.getJSONArray("tabs").strings()
            val groups = ui.has("groups")
            if (groups) require(ui.getString("groups") == "metro.groups@1" && "groups" in sources)
            val preview = if (!ui.has("preview")) null else {
                val config = ui.getJSONObject("preview")
                config.only("use", "tap", "buttons")
                require(config.getString("use") == "metro.preview@1")
                val tap = config.getString("tap")
                require(tap in setOf("share", "insert", "dismiss"))
                val buttons = config.getJSONArray("buttons").strings()
                require(buttons.size <= 3 && buttons.all { it in setOf("share", "insert", "front", "group", "delete") })
                require("group" !in buttons || groups)
                require("front" !in buttons || lib.optString("all_order") == "newest")
                Preview(tap, buttons)
            }
            val ranking = if (!ui.has("frequent")) Ranking() else {
                require("frequent" in sources)
                val rules = ui.getJSONObject("frequent")
                rules.only("minimum", "sort", "limit")
                val sort = rules.optString("sort", "count")
                require(sort in setOf("count", "recent"))
                Ranking(rules.number("minimum", 1..1000000, 1), sort == "recent",
                    rules.number("limit", 1..100000, Int.MAX_VALUE))
            }
            return AddonRuntime(columns, reorder, groups, preview = preview, ranking = ranking)
        }
    }
}
