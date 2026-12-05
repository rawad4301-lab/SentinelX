package com.sentinelx.data

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.Telephony
import android.telecom.TelecomManager
import com.sentinelx.domain.AppClassifier
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.sentinelx.domain.AppCategory
import com.sentinelx.domain.InstallSource
import com.sentinelx.domain.AppFacts
import com.sentinelx.domain.Assessment
import com.sentinelx.domain.RiskEngine

class AppScanner(private val context: Context) {
    private val stores = setOf(
        "com.android.vending", "com.sec.android.app.samsungapps",
        "com.huawei.appmarket", "com.xiaomi.mipicks", "com.amazon.venezia"
    )

    fun scan(): List<Assessment> {
        val pm = context.packageManager
        val accessibility = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty().split(':').mapNotNull { ComponentName.unflattenFromString(it)?.packageName }.toSet()
        val accessibilityTools = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(AccessibilityManager::class.java)
                ?.installedAccessibilityServiceList.orEmpty()
                .filter { it.isAccessibilityTool }
                .mapNotNull { it.resolveInfo?.serviceInfo?.packageName }.toSet()
        } else emptySet()
        // Capabilities of the services that are actually enabled, merged per package.
        val capabilities = context.getSystemService(AccessibilityManager::class.java)
            ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).orEmpty()
            .groupBy { it.resolveInfo?.serviceInfo?.packageName }
            .mapValues { (_, list) -> list.fold(0) { acc, i -> acc or i.capabilities } }
        val smsApp = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
        val dialer = context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        val cameras = handlers(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
        val maps = handlers(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0")))
        val admins = context.getSystemService(DevicePolicyManager::class.java)
            ?.activeAdmins.orEmpty().map { it.packageName }.toSet()

        return pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
            .filter { it.packageName != context.packageName }
            .mapNotNull { info ->
                val app = info.applicationInfo ?: return@mapNotNull null
                val isSystem = app.flags and ApplicationInfo.FLAG_SYSTEM != 0
                val kind = AppClassifier.classify(
                    declared = category(app),
                    defaultMessagingOrDialer = info.packageName == smsApp || info.packageName == dialer,
                    handlesCamera = info.packageName in cameras,
                    handlesMaps = info.packageName in maps,
                )
                val caps = capabilities[info.packageName]
                RiskEngine.assess(
                    AppFacts(
                        name = app.loadLabel(pm).toString(),
                        packageName = info.packageName,
                        grantedPermissions = granted(info),
                        isSystem = isSystem,
                        source = source(info.packageName, isSystem),
                        category = kind.category,
                        categoryEvidence = kind.evidence,
                        accessibilityReadsScreen = caps == null ||
                            caps and AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT != 0,
                        accessibilityGestures = caps == null ||
                            caps and AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES != 0,
                        declaredAccessibilityTool = info.packageName in accessibilityTools,
                        accessibilityEnabled = info.packageName in accessibility,
                        deviceAdmin = info.packageName in admins,
                    )
                )
            }.sortedByDescending { it.score }
    }

    private fun granted(info: PackageInfo): Set<String> {
        val names = info.requestedPermissions ?: return emptySet()
        val flags = info.requestedPermissionsFlags ?: return emptySet()
        return names.filterIndexed { i, _ ->
            flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
        }.toSet()
    }

    private fun source(pkg: String, isSystem: Boolean): InstallSource {
        if (isSystem) return InstallSource.SYSTEM
        return runCatching {
            val pm = context.packageManager
            var packageSource = 0
            val installer = if (Build.VERSION.SDK_INT >= 30) {
                val info = pm.getInstallSourceInfo(pkg)
                if (Build.VERSION.SDK_INT >= 33) packageSource = info.packageSource
                info.installingPackageName
            } else @Suppress("DEPRECATION") pm.getInstallerPackageName(pkg)
            val fromFile = Build.VERSION.SDK_INT >= 33 &&
                (packageSource == PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE ||
                    packageSource == PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)
            when {
                fromFile -> InstallSource.LOCAL_FILE
                installer in stores -> InstallSource.STORE
                installer == null -> InstallSource.UNKNOWN
                else -> InstallSource.OTHER
            }
        }.getOrDefault(InstallSource.UNKNOWN)
    }

    private fun handlers(intent: Intent): Set<String> = runCatching {
        context.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }.toSet()
    }.getOrDefault(emptySet())

    private fun category(app: ApplicationInfo): AppCategory = when (app.category) {
        ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_IMAGE -> AppCategory.MEDIA
        ApplicationInfo.CATEGORY_MAPS -> AppCategory.MAPS
        ApplicationInfo.CATEGORY_SOCIAL -> AppCategory.COMMUNICATION
        else -> AppCategory.GENERAL
    }
}
