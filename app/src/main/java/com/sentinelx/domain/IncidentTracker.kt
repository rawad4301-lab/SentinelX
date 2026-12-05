package com.sentinelx.domain

data class IncidentState(
    val packageName: String, val appName: String, val level: RiskLevel,
    val open: Boolean, val firstSeen: Long, val lastSeen: Long, val notifiedAt: Long?,
)

data class Reconciliation(
    val all: List<IncidentState>, val opened: List<IncidentState>,
    val escalated: List<IncidentState>, val resolved: List<IncidentState>,
)

/** One incident per app. A persisting condition updates it instead of creating another. */
object IncidentTracker {
    const val COOLDOWN = 24L * 60 * 60 * 1000

    fun reconcile(previous: List<IncidentState>, results: List<Assessment>, now: Long): Reconciliation {
        val old = previous.associateBy { it.packageName }.toMutableMap()
        val opened = mutableListOf<IncidentState>()
        val escalated = mutableListOf<IncidentState>()
        val resolved = mutableListOf<IncidentState>()
        val all = mutableListOf<IncidentState>()
        for (r in results.filter { it.level >= RiskLevel.HIGH }) {
            val o = old.remove(r.app.packageName)
            val next = when {
                o == null -> IncidentState(r.app.packageName, r.app.name, r.level, true, now, now, null).also { opened += it }
                !o.open -> {
                    // Quick flapping is logged again but not re-notified.
                    val keep = o.notifiedAt?.takeIf { now - it < COOLDOWN && r.level <= o.level }
                    o.copy(level = r.level, open = true, lastSeen = now, notifiedAt = keep).also { opened += it }
                }
                r.level > o.level -> o.copy(level = r.level, lastSeen = now, notifiedAt = null).also { escalated += it }
                else -> o.copy(level = r.level, lastSeen = now)
            }
            all += next
        }
        for (o in old.values) {
            if (o.open) o.copy(open = false, lastSeen = now).also { resolved += it; all += it } else all += o
        }
        return Reconciliation(all, opened, escalated, resolved)
    }
}
