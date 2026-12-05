package com.sentinelx

import com.sentinelx.domain.*
import org.junit.Assert.*
import org.junit.Test

class TrackingTest {
    private val facts = AppFacts("A", "a", setOf("android.permission.READ_SMS"), false, InstallSource.LOCAL_FILE, true, false)
    private val bad = RiskEngine.assess(facts)
    private val good = RiskEngine.assess(facts.copy(accessibilityEnabled = false))

    @Test fun persistingConditionOpensOnce() {
        val first = IncidentTracker.reconcile(emptyList(), listOf(bad), 1)
        val second = IncidentTracker.reconcile(first.all, listOf(bad), 2)
        assertEquals(1, first.opened.size)
        assertTrue(second.opened.isEmpty() && second.escalated.isEmpty() && second.resolved.isEmpty())
        assertEquals(1L, second.all.single().firstSeen)
    }

    @Test fun resolvesOnce() {
        val first = IncidentTracker.reconcile(emptyList(), listOf(bad), 1)
        val second = IncidentTracker.reconcile(first.all, listOf(good), 2)
        assertEquals(1, second.resolved.size)
        assertTrue(IncidentTracker.reconcile(second.all, listOf(good), 3).resolved.isEmpty())
    }

    @Test fun quickReopenIsNotRenotified() {
        val sent = IncidentTracker.reconcile(emptyList(), listOf(bad), 1).all.map { it.copy(notifiedAt = 1) }
        val closed = IncidentTracker.reconcile(sent, listOf(good), 2).all
        assertEquals(1L, IncidentTracker.reconcile(closed, listOf(bad), 3).all.single().notifiedAt)
        assertNull(IncidentTracker.reconcile(closed, listOf(bad), 2 * IncidentTracker.COOLDOWN).all.single().notifiedAt)
    }

    @Test fun userRoleOutranksDeclaration() =
        assertEquals(CategoryEvidence.USER_ROLE, AppClassifier.classify(AppCategory.MEDIA, true, true, true).evidence)

    @Test fun fallsBackToCapability() =
        assertEquals(AppCategory.MEDIA, AppClassifier.classify(AppCategory.GENERAL, false, true, false).category)

    @Test fun limitedAccessibilityScoresLower() {
        val limited = RiskEngine.assess(facts.copy(accessibilityReadsScreen = false, accessibilityGestures = false))
        assertTrue(limited.score < bad.score)
    }

    @Test fun assessmentAlwaysExplainsItself() {
        val empty = RiskEngine.assess(AppFacts("B", "b", emptySet(), false, InstallSource.UNKNOWN, false, false))
        assertTrue(empty.reasons.isNotEmpty() && empty.confidenceNotes.isNotEmpty())
        assertEquals(Confidence.LOW, empty.confidence)
    }
}
