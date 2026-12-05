package com.sentinelx.domain

enum class RiskLevel(val label: String) {
    SAFE("آمن"), LOW("منخفض الخطورة"), MEDIUM("متوسط الخطورة"),
    HIGH("مرتفع الخطورة"), CRITICAL("خطر حرج")
}

enum class InstallSource(val label: String) {
    STORE("متجر معروف"), SYSTEM("مثبت مع النظام"),
    LOCAL_FILE("ملف APK محلي أو منزّل"), OTHER("مثبّت بواسطة تطبيق آخر"), UNKNOWN("المصدر غير معروف")
}

/** Declared by the app itself, so it only explains a permission; it never clears a strong combination. */
enum class AppCategory { GENERAL, MEDIA, MAPS, COMMUNICATION }

data class AppFacts(
    val name: String,
    val packageName: String,
    val grantedPermissions: Set<String>,
    val isSystem: Boolean,
    val source: InstallSource,
    val accessibilityEnabled: Boolean,
    val deviceAdmin: Boolean,
    val category: AppCategory = AppCategory.GENERAL,
    val declaredAccessibilityTool: Boolean = false,
    val accessibilityReadsScreen: Boolean = true,
    val accessibilityGestures: Boolean = true,
    val categoryEvidence: CategoryEvidence = CategoryEvidence.NONE,
)

/** Confidence describes how complete the collected data is, never the probability of malice. */
enum class Confidence(val label: String) { LOW("منخفضة"), MEDIUM("متوسطة") }

data class Assessment(
    val app: AppFacts, val score: Int, val level: RiskLevel, val reasons: List<String>,
    val confidence: Confidence = Confidence.LOW, val confidenceNotes: List<String> = emptyList(),
)

/** Heuristic indicators only. A high score is a reason to review, not proof of infection. */
object RiskEngine {
    private const val P = "android.permission."
    val SENSITIVE = listOf(
        "READ_SMS", "RECEIVE_SMS", "RECORD_AUDIO", "CAMERA", "ACCESS_BACKGROUND_LOCATION",
        "ACCESS_FINE_LOCATION", "READ_CONTACTS", "READ_CALL_LOG"
    ).map { P + it }.toSet()

    fun assess(app: AppFacts): Assessment {
        fun has(name: String) = P + name in app.grantedPermissions
        val sms = has("READ_SMS") || has("RECEIVE_SMS")
        val mic = has("RECORD_AUDIO")
        val camera = has("CAMERA")
        val bgLocation = has("ACCESS_BACKGROUND_LOCATION")
        val reasons = mutableListOf<String>()

        // 1) Permissions on their own: capped, so they can never exceed LOW.
        var base = 0
        fun add(present: Boolean, points: Int, text: String, expected: Boolean = false) {
            if (!present) return
            if (expected) reasons += "$text (متوقع لفئة التطبيق)"
            else { base += points; reasons += text }
        }
        val media = app.category == AppCategory.MEDIA
        val comm = app.category == AppCategory.COMMUNICATION
        add(sms, 8, "يصل إلى الرسائل النصية", comm)
        add(mic, 5, "يستخدم الميكروفون", media || comm)
        add(camera, 4, "يستخدم الكاميرا", media || comm)
        add(bgLocation, 8, "يصل إلى الموقع في الخلفية", app.category == AppCategory.MAPS)
        add(has("ACCESS_FINE_LOCATION"), 3, "يصل إلى الموقع الدقيق", app.category == AppCategory.MAPS)
        add(has("READ_CONTACTS"), 3, "يقرأ جهات الاتصال", comm)
        add(has("READ_CALL_LOG"), 6, "يقرأ سجل المكالمات", comm)
        var score = base.coerceAtMost(25)

        // 2) Context: elevated control, and what it is combined with.
        val trusted = app.isSystem || app.source == InstallSource.STORE
        val localFile = app.source == InstallSource.LOCAL_FILE
        if (app.accessibilityEnabled) {
            val full = when {
                trusted && app.declaredAccessibilityTool -> 5
                trusted -> 15
                else -> 30
            }
            val powerful = app.accessibilityReadsScreen || app.accessibilityGestures
            score += if (powerful) full else full / 3
            val abilities = listOfNotNull(
                "قراءة محتوى الشاشة".takeIf { app.accessibilityReadsScreen },
                "تنفيذ إيماءات".takeIf { app.accessibilityGestures })
            reasons += "خدمة إمكانية الوصول مفعلة، " +
                if (powerful) "وقدراتها المعلنة: ${abilities.joinToString()}" else "دون قراءة الشاشة أو تنفيذ إيماءات"
        }
        if (app.deviceAdmin) { score += if (trusted) 8 else 18; reasons += "لديه صلاحية مسؤول الجهاز" }
        val control = app.accessibilityEnabled || app.deviceAdmin
        if (!trusted && app.accessibilityEnabled && app.accessibilityReadsScreen && sms) {
            score += 30; reasons += "تركيبة تستدعي المراجعة: تحكم بالشاشة مع وصول للرسائل خارج متجر معروف"
        }
        if (!trusted && control && (mic || camera) && bgLocation) {
            score += 25; reasons += "تركيبة تستدعي المراجعة: تحكم مرتفع مع تسجيل وتتبع في الخلفية"
        }
        // 3) Install source is never evidence by itself; it only adds weight to existing control.
        if (localFile && control) { score += 10; reasons += "مثبت من ملف ولديه تحكم مرتفع" }
        if (!app.isSystem && app.source != InstallSource.STORE) reasons += "معلومة: ${app.source.label} (ليس دليلاً على ضرر)"

        if (app.isSystem) score /= 4
        score = score.coerceIn(0, 100)
        val level = when {
            score >= 75 -> RiskLevel.CRITICAL
            score >= 50 -> RiskLevel.HIGH
            score >= 30 -> RiskLevel.MEDIUM
            score >= 10 -> RiskLevel.LOW
            else -> RiskLevel.SAFE
        }
        val notes = mutableListOf<String>()
        val sourceKnown = app.isSystem || app.source != InstallSource.UNKNOWN
        notes += if (sourceKnown) "مصدر التثبيت: ${app.source.label}" else "مصدر التثبيت غير معروف"
        notes += "دليل الفئة: ${app.categoryEvidence.label}"
        notes += "لم يُفحص محتوى التطبيق ولا سلوكه"
        val confidence = if (sourceKnown && app.categoryEvidence != CategoryEvidence.NONE) Confidence.MEDIUM else Confidence.LOW
        if (reasons.isEmpty()) reasons += "لا مؤشرات ضمن البيانات المفحوصة"
        return Assessment(app, score, level, reasons, confidence, notes)
    }
}
