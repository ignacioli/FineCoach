// fictional-data: capability fixtures contain no personal data.
package com.ignacioli.finecoach

import org.junit.Assert.assertThrows
import org.junit.Test
import org.w3c.dom.Element

internal object CapabilityPolicy {
    private const val permission = "com.ignacioli.finecoach.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
    fun validate(manifest: Element, variant: String) {
        require(variant in MergedPrivacyInputs.variants)
        fun Element.attr(name: String) = getAttributeNS(MergedPrivacyInputs.ANDROID, name)
        val requested = MergedPrivacyInputs.children(manifest).filter { it.tagName.startsWith("uses-permission") }
        require(requested.size == 6 && requested.all { it.tagName == "uses-permission" } &&
            requested.map { it.attr("name") }.toSet() == setOf("android.permission.WAKE_LOCK", permission, "android.permission.POST_PROMOTED_NOTIFICATIONS", "android.permission.POST_NOTIFICATIONS", "android.permission.SCHEDULE_EXACT_ALARM", "android.permission.RECEIVE_BOOT_COMPLETED"))
        require(requested.none { it.hasAttributeNS(MergedPrivacyInputs.ANDROID, "maxSdkVersion") })
        require(requested.none { it.attr("name") in setOf("android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE", "android.permission.FOREGROUND_SERVICE") })
        require((0 until manifest.getElementsByTagName("service").length).none {
            (manifest.getElementsByTagName("service").item(it) as Element).attr("name") == "androidx.work.impl.foreground.SystemForegroundService"
        })
        val declared = MergedPrivacyInputs.children(manifest).filter { it.tagName == "permission" }
        require(declared.size == 1 && declared.single().attr("name") == permission && declared.single().attr("protectionLevel") == "signature")
        val providers = manifest.getElementsByTagName("provider")
        val reports = (0 until providers.length).map { providers.item(it) as Element }.single { it.attr("name") == "androidx.core.content.FileProvider" }
        require(reports.attr("authorities") == "com.ignacioli.finecoach.reports" && reports.attr("exported") == "false" && reports.attr("grantUriPermissions") == "true")
        val paths = MergedPrivacyInputs.children(reports).single()
        require(paths.tagName == "meta-data" && paths.attr("name") == "android.support.FILE_PROVIDER_PATHS" && paths.attr("resource") == "@xml/share_report_paths")
        val instrumentation =
 MergedPrivacyInputs.children(manifest).filter { it.tagName == "instrumentation" }
        if (variant == "debug") {
            require(instrumentation.size == 1)
            require(instrumentation.single().attr("name") == "com.ignacioli.finecoach.seed.DebugSeedInstrumentation")
            require(instrumentation.single().attr("targetPackage") == "com.ignacioli.finecoach")
            require(instrumentation.single().attr("functionalTest") == "true")
        } else require(instrumentation.isEmpty()) { "Release must not expose instrumentation" }
        val app = manifest.getElementsByTagName("application").item(0) as Element
        val components = MergedPrivacyInputs.children(app).filter { it.tagName in setOf("activity", "activity-alias", "service", "receiver", "provider") }
        val expectedComponents = setOf(
            "activity" to "com.ignacioli.finecoach.MainActivity",
            "receiver" to "androidx.profileinstaller.ProfileInstallReceiver",
            "receiver" to "com.ignacioli.finecoach.notifications.RestNotificationReceiver",
            "receiver" to "com.ignacioli.finecoach.notifications.SessionOngoingDeleteReceiver",
            "receiver" to "com.ignacioli.finecoach.notifications.ReminderRescheduleReceiver",
            "provider" to "androidx.startup.InitializationProvider",
            "provider" to "androidx.core.content.FileProvider",
            // Library entry contributed by room-runtime 2.8.5 in both variants.
            "service" to "androidx.room.MultiInstanceInvalidationService",
            "activity" to "androidx.glance.appwidget.action.ActionTrampolineActivity",
            "activity" to "androidx.glance.appwidget.action.InvisibleActionTrampolineActivity",
            "service" to "androidx.glance.appwidget.GlanceRemoteViewsService",
            "service" to "androidx.core.widget.RemoteViewsCompatService",
            "service" to "androidx.work.impl.background.systemalarm.SystemAlarmService",
            "service" to "androidx.work.impl.background.systemjob.SystemJobService",
            "receiver" to "com.ignacioli.finecoach.widget.TodayWidgetReceiver",
            "receiver" to "com.ignacioli.finecoach.widget.TodayWidgetRefreshReceiver",
            "receiver" to "androidx.glance.appwidget.action.ActionCallbackBroadcastReceiver",
            "receiver" to "androidx.glance.appwidget.UnmanagedSessionReceiver",
            "receiver" to "androidx.glance.appwidget.MyPackageReplacedReceiver",
            "receiver" to "androidx.work.impl.utils.ForceStopRunnable\$BroadcastReceiver",
            "receiver" to "androidx.work.impl.background.systemalarm.ConstraintProxy\$BatteryChargingProxy",
            "receiver" to "androidx.work.impl.background.systemalarm.ConstraintProxy\$BatteryNotLowProxy",
            "receiver" to "androidx.work.impl.background.systemalarm.ConstraintProxy\$StorageNotLowProxy",
            "receiver" to "androidx.work.impl.background.systemalarm.ConstraintProxy\$NetworkStateProxy",
            "receiver" to "androidx.work.impl.background.systemalarm.RescheduleReceiver",
            "receiver" to "androidx.work.impl.background.systemalarm.ConstraintProxyUpdateReceiver",
            "receiver" to "androidx.work.impl.diagnostics.DiagnosticsReceiver",
        ) + if (variant == "debug") setOf("activity" to "androidx.activity.ComponentActivity") else emptySet()
        require(components.size == expectedComponents.size &&
            components.map { it.tagName to it.attr("name") }.toSet() == expectedComponents)
        val protectedExports = mapOf(
            "androidx.profileinstaller.ProfileInstallReceiver" to "android.permission.DUMP",
            "androidx.work.impl.diagnostics.DiagnosticsReceiver" to "android.permission.DUMP",
            "androidx.work.impl.background.systemjob.SystemJobService" to "android.permission.BIND_JOB_SERVICE",
            "androidx.glance.appwidget.GlanceRemoteViewsService" to "android.permission.BIND_REMOTEVIEWS",
        )
        val external = components.filter { it.attr("exported") == "true" }
        require(external.map { it.attr("name") }.toSet() == protectedExports.keys + "com.ignacioli.finecoach.MainActivity")
        protectedExports.forEach { (name, permission) ->
            require(external.single { it.attr("name") == name }.attr("permission") == permission)
        }
        val receiver = external.single { it.attr("name") == "androidx.profileinstaller.ProfileInstallReceiver" }
        val launcher = external.single { it.tagName == "activity" }
        val shortcuts = MergedPrivacyInputs.children(launcher).filter { it.tagName == "meta-data" }
        require(shortcuts.size == 1 && shortcuts.single().attr("name") == "android.app.shortcuts" &&
            shortcuts.single().attr("resource") == "@xml/shortcuts")
        val filters = MergedPrivacyInputs.children(launcher).filter { it.tagName == "intent-filter" }
        require(filters.size == 3)
        val mainFilters = filters.filter { f ->
            MergedPrivacyInputs.children(f).map { it.tagName to it.attr("name") }.toSet() == setOf(
                "action" to "android.intent.action.MAIN", "category" to "android.intent.category.LAUNCHER")
        }
        require(mainFilters.size == 1)
        val viewFilters = filters - mainFilters.single()
        require(viewFilters.size == 2)
        val mimeFlags = viewFilters.map { filter ->
            val children = MergedPrivacyInputs.children(filter)
            val nonData = children.filter { it.tagName != "data" }.map { it.tagName to it.attr("name") }.toSet()
            require(nonData == setOf(
                "action" to "android.intent.action.VIEW",
                "category" to "android.intent.category.DEFAULT",
                "category" to "android.intent.category.BROWSABLE",
            ))
            val dataNodes = children.filter { it.tagName == "data" }
            require(dataNodes.size == 2)
            require(dataNodes.map { it.attr("scheme") }.toSet() == setOf("content", "file"))
            require(dataNodes.all { it.attr("host") == "*" && it.attr("pathPattern") == ".*\\\\.fcarchive" })
            require(dataNodes.none { it.attr("pathPattern").contains("fcbackup", ignoreCase = true) })
            val mimes = dataNodes.map { it.attr("mimeType") }.toSet()
            require(mimes == setOf("*/*") || mimes == setOf(""))
            mimes == setOf("*/*")
        }.toSet()
        require(mimeFlags == setOf(true, false))
        require(components.filter { it !in external }.all {
            it.attr("exported") == "false" || (it.attr("name") == "androidx.core.widget.RemoteViewsCompatService" && it.attr("exported").isEmpty() && it.attr("permission") == "android.permission.BIND_REMOTEVIEWS")
        })
        val widget = components.single { it.attr("name") == "com.ignacioli.finecoach.widget.TodayWidgetReceiver" }
        require(MergedPrivacyInputs.children(widget).any { it.tagName == "meta-data" && it.attr("name") == "android.appwidget.provider" && it.attr("resource") == "@xml/today_widget_info" })

        val roomService = components.single { it.tagName == "service" && it.attr("name") == "androidx.room.MultiInstanceInvalidationService" }
        require(roomService.attr("exported") == "false") { "Room invalidation service must not be exported" }
        require(MergedPrivacyInputs.children(roomService).none { it.tagName == "intent-filter" }) { "Room invalidation service must not have intent filters" }
    }
}

class CapabilityManifestTests {
    @Test fun debugMergedManifestHasOnlyApprovedCapabilities() = validateVariant("debug")
    @Test fun releaseMergedManifestHasOnlyApprovedCapabilities() = validateVariant("release")
    @Test fun rejectsUnexpectedInstrumentation() {
        for (variant in MergedPrivacyInputs.variants) {
            val manifest = MergedPrivacyInputs.manifest(variant)
            val entry = manifest.ownerDocument.createElement("instrumentation")
            entry.setAttributeNS(MergedPrivacyInputs.ANDROID, "android:name", "fictional.UnapprovedInstrumentation")
            entry.setAttributeNS(MergedPrivacyInputs.ANDROID, "android:targetPackage", "com.ignacioli.finecoach")
            manifest.appendChild(entry)
            assertThrows(IllegalArgumentException::class.java) { CapabilityPolicy.validate(manifest, variant) }
        }
    }
    private fun validateVariant(variant: String) {
        val manifest = MergedPrivacyInputs.manifest(variant)
        CapabilityPolicy.validate(manifest, variant)
        val app = manifest.getElementsByTagName("application").item(0) as Element
        require(app.getAttributeNS(MergedPrivacyInputs.ANDROID, "allowBackup") == "false")
        BackupRulePolicy.extraction(MergedPrivacyInputs.resource(variant, app.getAttributeNS(MergedPrivacyInputs.ANDROID, "dataExtractionRules")))
        if (variant == "release") require(app.getAttributeNS(MergedPrivacyInputs.ANDROID, "debuggable") != "true")
    }
    @Test fun rejectsInternetPermissionFixture() {
        val manifest = MergedPrivacyInputs.manifest("debug")
        val permission = manifest.ownerDocument.createElement("uses-permission")
        permission.setAttributeNS(MergedPrivacyInputs.ANDROID, "android:name", "android.permission.INTERNET")
        manifest.appendChild(permission)
        assertThrows(IllegalArgumentException::class.java) { CapabilityPolicy.validate(manifest, "debug") }
    }
    @Test fun rejectsUnexpectedExportedEntryFixture() {
        val manifest = MergedPrivacyInputs.manifest("debug")
        val service = manifest.ownerDocument.createElement("service")
        service.setAttributeNS(MergedPrivacyInputs.ANDROID, "android:name", "fictional.UnapprovedService")
        service.setAttributeNS(MergedPrivacyInputs.ANDROID, "android:exported", "true")
        manifest.getElementsByTagName("application").item(0).appendChild(service)
        assertThrows(IllegalArgumentException::class.java) { CapabilityPolicy.validate(manifest, "debug") }
    }
    @Test fun rejectsNonSignaturePermissionFixture() {
        val manifest = MergedPrivacyInputs.manifest("debug")
        (manifest.getElementsByTagName("permission").item(0) as Element)
            .setAttributeNS(MergedPrivacyInputs.ANDROID, "android:protectionLevel", "normal")
        assertThrows(IllegalArgumentException::class.java) { CapabilityPolicy.validate(manifest, "debug") }
    }
    @Test fun rejectsExportedRoomInvalidationServiceFixture() {
        for (variant in MergedPrivacyInputs.variants) {
            val manifest = MergedPrivacyInputs.manifest(variant)
            val service = MergedPrivacyInputs.children(manifest.getElementsByTagName("application").item(0) as Element)
                .single { it.tagName == "service" && it.getAttributeNS(MergedPrivacyInputs.ANDROID, "name") == "androidx.room.MultiInstanceInvalidationService" }
            service.setAttributeNS(MergedPrivacyInputs.ANDROID, "android:exported", "true")
            assertThrows(IllegalArgumentException::class.java) { CapabilityPolicy.validate(manifest, variant) }
        }
    }
    @Test fun rejectsProfileReceiverWithoutDumpPermissionFixture() {
        for (value in listOf("", "android.permission.INTERNET")) {
            val manifest = MergedPrivacyInputs.manifest("debug")
            val receiver = MergedPrivacyInputs.children(manifest.getElementsByTagName("application").item(0) as Element)
                .single { it.tagName == "receiver" && it.getAttributeNS(MergedPrivacyInputs.ANDROID, "name") == "androidx.profileinstaller.ProfileInstallReceiver" }
            if (value.isEmpty()) receiver.removeAttributeNS(MergedPrivacyInputs.ANDROID, "permission")
            else receiver.setAttributeNS(MergedPrivacyInputs.ANDROID, "android:permission", value)
            assertThrows(IllegalArgumentException::class.java) { CapabilityPolicy.validate(manifest, "debug") }
        }
    }
    @Test fun rejectsReleaseWithDebugTestHostFixture() {
        val manifest = MergedPrivacyInputs.manifest("release")
        val activity = manifest.ownerDocument.createElement("activity")
        activity.setAttributeNS(MergedPrivacyInputs.ANDROID, "android:name", "androidx.activity.ComponentActivity")
        activity.setAttributeNS(MergedPrivacyInputs.ANDROID, "android:exported", "false")
        manifest.getElementsByTagName("application").item(0).appendChild(activity)
        assertThrows(IllegalArgumentException::class.java) { CapabilityPolicy.validate(manifest, "release") }
    }
    @Test fun rejectsFcbackupOrHttpViewIntentFilterFixture() {
        for (dataXml in listOf(
            """<data android:scheme="content" android:host="*" android:pathPattern=".*\\.fcbackup" />""",
            """<data android:scheme="https" android:host="example.invalid" android:pathPattern=".*\\.fcarchive" />""",
        )) {
            val manifest = MergedPrivacyInputs.manifest("debug")
            val main = MergedPrivacyInputs.children(manifest.getElementsByTagName("application").item(0) as Element)
                .single { it.tagName == "activity" && it.getAttributeNS(MergedPrivacyInputs.ANDROID, "name") == "com.ignacioli.finecoach.MainActivity" }
            val fragment = MergedPrivacyInputs.parse(
                "<root xmlns:android=\"${MergedPrivacyInputs.ANDROID}\"><intent-filter><action android:name=\"android.intent.action.VIEW\" /><category android:name=\"android.intent.category.DEFAULT\" /><category android:name=\"android.intent.category.BROWSABLE\" />$dataXml</intent-filter></root>",
            )
            main.appendChild(manifest.ownerDocument.importNode(fragment.firstChild, true))
            assertThrows(IllegalArgumentException::class.java) { CapabilityPolicy.validate(manifest, "debug") }
        }
    }
}
