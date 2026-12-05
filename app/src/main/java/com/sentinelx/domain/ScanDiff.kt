package com.sentinelx.domain

data class Snapshot(
    val packageName: String, val name: String, val level: RiskLevel,
    val permissions: Set<String>, val accessibility: Boolean, val admin: Boolean,
)

enum class ChangeType(val label: String) {
    NEW_APP("تطبيق جديد"), REMOVED_APP("تطبيق أزيل"), NEW_PERMISSION("أذونات حساسة جديدة"),
    ACCESSIBILITY_ON("تفعيل إمكانية الوصول"), ADMIN_ON("تفعيل مسؤول الجهاز"),
    RISK_UP("ارتفاع الخطورة"), RISK_DOWN("انخفاض الخطورة")
}

data class Change(val type: ChangeType, val packageName: String, val name: String, val level: RiskLevel, val detail: String = "")

fun Assessment.toSnapshot() = Snapshot(
    app.packageName, app.name, level, app.grantedPermissions.intersect(RiskEngine.SENSITIVE),
    app.accessibilityEnabled, app.deviceAdmin
)

object ScanDiff {
    /** A null previous scan is the baseline and produces no changes. */
    fun compare(previous: List<Snapshot>?, current: List<Snapshot>): List<Change> {
        if (previous == null) return emptyList()
        val old = previous.associateBy { it.packageName }
        val now = current.associateBy { it.packageName }
        val out = mutableListOf<Change>()
        fun add(type: ChangeType, s: Snapshot, detail: String = "") {
            out += Change(type, s.packageName, s.name, s.level, detail)
        }
        for (c in current) {
            val o = old[c.packageName]
            if (o == null) { add(ChangeType.NEW_APP, c); continue }
            val gained = c.permissions - o.permissions
            if (gained.isNotEmpty()) add(ChangeType.NEW_PERMISSION, c, gained.sorted().joinToString { it.substringAfterLast('.') })
            if (c.accessibility && !o.accessibility) add(ChangeType.ACCESSIBILITY_ON, c)
            if (c.admin && !o.admin) add(ChangeType.ADMIN_ON, c)
            if (c.level > o.level) add(ChangeType.RISK_UP, c, "${o.level.label} ← ${c.level.label}")
            if (c.level < o.level) add(ChangeType.RISK_DOWN, c, "${o.level.label} ← ${c.level.label}")
        }
        previous.filter { it.packageName !in now }.forEach { add(ChangeType.REMOVED_APP, it) }
        return out
    }

    fun needsAlert(c: Change) = c.type == ChangeType.ACCESSIBILITY_ON || c.type == ChangeType.ADMIN_ON ||
        (c.type != ChangeType.REMOVED_APP && c.type != ChangeType.RISK_DOWN && c.level >= RiskLevel.HIGH)
}
