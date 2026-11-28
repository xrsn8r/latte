package app.latte.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.exp

/**
 * Tracks launches to power "Suggestions" in the App Library and Spotlight.
 * Each launch adds weight that decays with a ~5 day half-life, so habits win but stale apps fade.
 */
class UsageTracker(context: Context) {
    private val prefs = context.getSharedPreferences("latte_usage", Context.MODE_PRIVATE)
    private val _scores = MutableStateFlow(load())
    val scores: StateFlow<Map<String, Float>> = _scores.asStateFlow()

    private data class Entry(val score: Float, val at: Long)

    private fun load(): Map<String, Float> {
        val now = System.currentTimeMillis()
        return prefs.all.mapNotNull { (k, v) ->
            val parts = (v as? String)?.split(':') ?: return@mapNotNull null
            val score = parts.getOrNull(0)?.toFloatOrNull() ?: return@mapNotNull null
            val at = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
            k to decay(Entry(score, at), now)
        }.toMap()
    }

    private fun decay(e: Entry, now: Long): Float {
        val days = (now - e.at) / 86_400_000.0
        return (e.score * exp(-days * 0.1386)).toFloat() // ln(2)/5
    }

    fun recordLaunch(key: String) {
        val now = System.currentTimeMillis()
        val updated = (_scores.value[key] ?: 0f) + 1f
        _scores.value = _scores.value + (key to updated)
        prefs.edit { putString(key, "$updated:$now") }
    }

    fun suggestions(apps: List<AppEntry>, count: Int): List<AppEntry> {
        val scores = _scores.value
        return apps.filter { (scores[it.key] ?: 0f) > 0f }
            .sortedByDescending { scores[it.key] ?: 0f }
            .take(count)
    }
}
