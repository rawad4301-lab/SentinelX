package com.sentinelx

import com.sentinelx.domain.*
import org.junit.Assert.*
import org.junit.Test

class RiskEngineTest {
    private fun perms(vararg n: String) = n.map { "android.permission.$it" }.toSet()
    private val app = AppFacts("t", "t", emptySet(), false, InstallSource.STORE, false, false)

    @Test fun noPermissionsIsSafe() = assertEquals(RiskLevel.SAFE, RiskEngine.assess(app).level)

    @Test fun unknownSourceAloneAddsNothing() =
        assertEquals(0, RiskEngine.assess(app.copy(source = InstallSource.UNKNOWN)).score)

    @Test fun manyPermissionsAloneStayLow() {
        val all = app.copy(source = InstallSource.UNKNOWN, grantedPermissions = RiskEngine.SENSITIVE)
        assertEquals(RiskLevel.LOW, RiskEngine.assess(all).level)
    }

    @Test fun cameraAppIsSafe() {
        val cam = app.copy(category = AppCategory.MEDIA, grantedPermissions = perms("CAMERA", "RECORD_AUDIO"))
        assertEquals(RiskLevel.SAFE, RiskEngine.assess(cam).level)
    }

    @Test fun storeAccessibilityToolIsNotFlagged() {
        val reader = app.copy(accessibilityEnabled = true, declaredAccessibilityTool = true,
            grantedPermissions = perms("CAMERA", "RECORD_AUDIO", "ACCESS_FINE_LOCATION"))
        assertTrue(RiskEngine.assess(reader).level < RiskLevel.MEDIUM)
    }

    @Test fun sideloadedAccessibilityWithSmsIsHighOrAbove() {
        val x = app.copy(source = InstallSource.LOCAL_FILE, accessibilityEnabled = true, grantedPermissions = perms("READ_SMS"))
        assertTrue(RiskEngine.assess(x).level >= RiskLevel.HIGH)
    }

    @Test fun selfDeclaredFlagsDoNotClearStrongCombination() {
        val x = app.copy(source = InstallSource.UNKNOWN, accessibilityEnabled = true, declaredAccessibilityTool = true,
            category = AppCategory.COMMUNICATION, grantedPermissions = perms("RECEIVE_SMS"))
        assertTrue(RiskEngine.assess(x).level >= RiskLevel.HIGH)
    }

    @Test fun scoreIsCapped() {
        val x = app.copy(source = InstallSource.LOCAL_FILE, accessibilityEnabled = true, deviceAdmin = true,
            grantedPermissions = RiskEngine.SENSITIVE)
        assertEquals(100, RiskEngine.assess(x).score)
    }

    private val snap = Snapshot("a", "A", RiskLevel.LOW, emptySet(), false, false)

    @Test fun firstScanIsBaseline() = assertTrue(ScanDiff.compare(null, listOf(snap)).isEmpty())

    @Test fun identicalScansHaveNoChanges() = assertTrue(ScanDiff.compare(listOf(snap), listOf(snap)).isEmpty())

    @Test fun detectsAddedAndRemoved() {
        val types = ScanDiff.compare(listOf(snap), listOf(snap.copy(packageName = "b"))).map { it.type }
        assertEquals(listOf(ChangeType.NEW_APP, ChangeType.REMOVED_APP), types)
    }

    @Test fun detectsPermissionAndAccessibility() {
        val next = snap.copy(permissions = perms("CAMERA"), accessibility = true, level = RiskLevel.HIGH)
        val c = ScanDiff.compare(listOf(snap), listOf(next))
        assertEquals(listOf(ChangeType.NEW_PERMISSION, ChangeType.ACCESSIBILITY_ON, ChangeType.RISK_UP), c.map { it.type })
        assertTrue(c.all(ScanDiff::needsAlert))
    }

    @Test fun removalDoesNotAlert() =
        assertFalse(ScanDiff.compare(listOf(snap.copy(level = RiskLevel.CRITICAL)), emptyList()).any(ScanDiff::needsAlert))
}
