// fictional-data: source policy fixtures are invented code snippets.
package com.ignacioli.finecoach

import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.Assert.assertThrows
import org.w3c.dom.Element

internal object ScopeBoundaryPolicy {
    // Deliberately scans imports, aliases, calls and resource declarations, not
    // business words in text. Generic DS demonstration text is permitted.
    private val forbidden = mapOf(
        "archive-deferred" to Regex("""\b(?:ArchiveImport\w*|ArchiveViewer\w*|ACTION_VIEW)\b|android.intent.action.VIEW|<data[^>]*fcarchive""", RegexOption.IGNORE_CASE),
        "archive-export" to Regex("""\bArchiveExport\w*\b"""),
        "static-shortcut" to Regex("<\\s*shortcuts?\\b|android\\.app\\.shortcuts", RegexOption.IGNORE_CASE),
        "dynamic-shortcut" to Regex("\\b(?:ShortcutManager(?:Compat)?|ShortcutInfo(?:Compat)?|setDynamicShortcuts|addDynamicShortcuts|pushDynamicShortcut)\\b"),
        "pinned-shortcut" to Regex("\\b(?:requestPinShortcut|createShortcutResultIntent|ACTION_CREATE_SHORTCUT|INSTALL_SHORTCUT)\\b"),
        "assistant" to Regex("actions\\.intent\\.|com\\.google\\.android\\.actions|<\\s*(?:capability|capability-binding|app-actions)\\b|VoiceInteraction(?:Service|Session)|AppActions", RegexOption.IGNORE_CASE),
        "exact-alarms" to Regex("\\b(?:SCHEDULE_EXACT_ALARM|USE_EXACT_ALARM|setExact(?:AndAllowWhileIdle)?|setAlarmClock)\\b"),
        // S1-D08 / T013c: only the notification adapter, Activity bridge and manifest are approved.
        "notifications" to Regex("\\b(?:NotificationManager(?:Compat)?|NotificationChannel|NotificationCompat|AlarmManager|POST_NOTIFICATIONS|SCHEDULE_EXACT_ALARM|USE_EXACT_ALARM)\\b"),
        "widgets" to Regex("\\b(?:AppWidgetProvider|AppWidgetManager|GlanceAppWidget|RemoteViews|LiveActivity)\\b|android\\.appwidget"),
        "container-codecs" to Regex("\\b(?:FcbkCodec|FcpaCodec)\\b", RegexOption.IGNORE_CASE),
        "containers-and-sharing" to Regex("\\b(?:BackupFileCodec|ArchiveFileCodec|ShareReport|FileProvider|ACTION_SEND|ACTION_SEND_MULTIPLE|ACTION_OPEN_DOCUMENT|ACTION_CREATE_DOCUMENT)\\b", RegexOption.IGNORE_CASE),
        "deferred-business-entry" to Regex("\\b(?:Appointment|Trend|Insight|Backup|Archive|ShareReport)(?:Screen|Route|Activity)\\b"),
    )
    private fun isMainActivity(path: String): Boolean = path.endsWith("MainActivity.kt")

    private data class ParsedCall(val signature: String, val arguments: String)

    internal fun stripCommentsPreservingStrings(source: String): String {
        return stripComments(source, stripStrings = false)
    }

    private fun stripComments(source: String, stripStrings: Boolean): String {
        val out = StringBuilder(source.length)
        var index = 0
        var mode = Mode.CODE
        var escaped = false
        var blockDepth = 0
        val templates = mutableListOf<Pair<Mode, Int>>()

        fun startsWithAt(token: String): Boolean = source.regionMatches(index, token, 0, token.length)

        fun consumeTemplate(): Boolean {
            if (!stripStrings || source[index] != '$') return false
            if (source.getOrNull(index + 1) == '{') {
                templates += mode to 1
                mode = Mode.CODE
                out.append(' ')
                index += 2
                return true
            }
            val start = index + 1
            if (start >= source.length || !(source[start].isLetter() || source[start] == '_')) return false
            index = start + 1
            while (index < source.length && (source[index].isLetterOrDigit() || source[index] == '_')) index += 1
            out.append(' ').append(source, start, index).append(' ')
            return true
        }

        while (index < source.length) {
            val current = source[index]
            when (mode) {
                Mode.CODE -> {
                    when {
                        templates.isNotEmpty() && current in "{}" -> {
                            val (returnMode, depth) = templates.last()
                            val nextDepth = depth + if (current == '{') 1 else -1
                            if (nextDepth == 0) {
                                templates.removeAt(templates.lastIndex)
                                mode = returnMode
                                out.append(' ')
                            } else {
                                templates[templates.lastIndex] = returnMode to nextDepth
                                out.append(current)
                            }
                            index += 1
                        }
                        startsWithAt("//") -> {
                            mode = Mode.LINE_COMMENT
                            index += 2
                        }
                        startsWithAt("/*") -> {
                            mode = Mode.BLOCK_COMMENT
                            blockDepth = 1
                            index += 2
                        }
                        startsWithAt("\"\"\"") -> {
                            mode = Mode.TRIPLE_QUOTED_STRING
                            out.append(if (stripStrings) " " else "\"\"\"")
                            index += 3
                        }
                        current == '"' -> {
                            mode = Mode.STRING
                            escaped = false
                            out.append(if (stripStrings) ' ' else current)
                            index += 1
                        }
                        current == '\'' -> {
                            mode = Mode.CHAR_LITERAL
                            escaped = false
                            out.append(current)
                            index += 1
                        }
                        else -> {
                            out.append(current)
                            index += 1
                        }
                    }
                }
                Mode.LINE_COMMENT -> {
                    if (current == '\n') {
                        out.append('\n')
                        mode = Mode.CODE
                    }
                    index += 1
                }
                Mode.BLOCK_COMMENT -> {
                    when {
                        startsWithAt("/*") -> {
                            blockDepth += 1
                            index += 2
                        }
                        startsWithAt("*/") -> {
                            blockDepth -= 1
                            index += 2
                            if (blockDepth == 0) mode = Mode.CODE
                        }
                        current == '\n' -> {
                            out.append('\n')
                            index += 1
                        }
                        else -> index += 1
                    }
                }
                Mode.STRING -> {
                    if (!escaped && consumeTemplate()) continue
                    if (!stripStrings) out.append(current)
                    if (escaped) {
                        escaped = false
                    } else {
                        when (current) {
                            '\\' -> escaped = true
                            '"' -> mode = Mode.CODE
                        }
                    }
                    index += 1
                }
                Mode.TRIPLE_QUOTED_STRING -> {
                    if (consumeTemplate()) continue
                    if (startsWithAt("\"\"\"")) {
                        if (!stripStrings) out.append("\"\"\"")
                        mode = Mode.CODE
                        index += 3
                    } else {
                        if (!stripStrings || current == '\n') out.append(current)
                        index += 1
                    }
                }
                Mode.CHAR_LITERAL -> {
                    out.append(current)
                    if (escaped) {
                        escaped = false
                    } else {
                        when (current) {
                            '\\' -> escaped = true
                            '\'' -> mode = Mode.CODE
                        }
                    }
                    index += 1
                }
            }
        }
        return out.toString()
    }

    private enum class Mode {
        CODE,
        LINE_COMMENT,
        BLOCK_COMMENT,
        STRING,
        TRIPLE_QUOTED_STRING,
        CHAR_LITERAL,
    }

    private fun splitTopLevelArguments(arguments: String): List<String> {
        val values = mutableListOf<String>()
        var depthParen = 0
        var depthBrace = 0
        var depthBracket = 0
        var inString = false
        var escaped = false
        var start = 0
        for (index in arguments.indices) {
            val current = arguments[index]
            if (inString) {
                if (current == '"' && !escaped) inString = false
                escaped = current == '\\' && !escaped
                if (current != '\\') escaped = false
                continue
            }
            when (current) {
                '"' -> inString = true
                '(' -> depthParen += 1
                ')' -> depthParen = maxOf(0, depthParen - 1)
                '{' -> depthBrace += 1
                '}' -> depthBrace = maxOf(0, depthBrace - 1)
                '[' -> depthBracket += 1
                ']' -> depthBracket = maxOf(0, depthBracket - 1)
                ',' -> if (depthParen == 0 && depthBrace == 0 && depthBracket == 0) {
                    values += arguments.substring(start, index).trim()
                    start = index + 1
                }
            }
        }
        val tail = arguments.substring(start).trim()
        if (tail.isNotEmpty()) values += tail
        return values
    }

    private fun collectCalls(source: String, name: String): List<ParsedCall> {
        val calls = mutableListOf<ParsedCall>()
        var index = 0
        while (index < source.length) {
            val found = source.indexOf(name, index)
            if (found < 0) break
            val before = found - 1
            val after = found + name.length
            val isWordBoundaryBefore = before < 0 || !(source[before].isLetterOrDigit() || source[before] == '_')
            val isWordBoundaryAfter = after >= source.length || !(source[after].isLetterOrDigit() || source[after] == '_')
            if (!isWordBoundaryBefore || !isWordBoundaryAfter) {
                index = found + name.length
                continue
            }
            var cursor = found + name.length
            while (cursor < source.length && source[cursor].isWhitespace()) cursor += 1
            if (cursor >= source.length) break
            if (source[cursor] == '<') {
                var genericDepth = 1
                cursor += 1
                while (cursor < source.length && genericDepth > 0) {
                    when (source[cursor]) {
                        '<' -> genericDepth += 1
                        '>' -> genericDepth -= 1
                    }
                    cursor += 1
                }
                while (cursor < source.length && source[cursor].isWhitespace()) cursor += 1
            }
            if (cursor >= source.length || source[cursor] != '(') {
                index = found + name.length
                continue
            }
            val signature = source.substring(found, cursor).trim()
            val argumentStart = cursor + 1
            var depth = 1
            var inString = false
            var escaped = false
            cursor = argumentStart
            while (cursor < source.length && depth > 0) {
                val current = source[cursor]
                if (inString) {
                    if (current == '"' && !escaped) inString = false
                    escaped = current == '\\' && !escaped
                    if (current != '\\') escaped = false
                    cursor += 1
                    continue
                }
                if (current == '"') {
                    inString = true
                    cursor += 1
                    continue
                }
                when (current) {
                    '(' -> depth += 1
                    ')' -> depth -= 1
                }
                cursor += 1
            }
            require(depth == 0) { "Unapproved product route: malformed call in $name" }
            val arguments = source.substring(argumentStart, cursor - 1)
            calls += ParsedCall(signature = signature, arguments = arguments)
            index = cursor
        }
        return calls
    }

    private fun routeExpression(arguments: String, named: String): String? {
        val topLevel = splitTopLevelArguments(arguments)
        val namedArgument = topLevel.firstOrNull { it.startsWith("$named =") }
        return if (namedArgument != null) namedArgument.substringAfter('=').trim() else null
    }

    private fun isApprovedRouteExpression(path: String, expression: String): Boolean {
        val candidate = expression.trim()
        if (candidate in setOf("S2Routes.CALENDAR", "S2Routes.APPOINTMENT_CREATE", "S2Routes.APPOINTMENT_EDIT", "S2Routes.SETTINGS")) return true
        if (Regex("S1Routes\\.[A-Z][A-Z0-9_]*").matches(candidate)) return true
        if (isMainActivity(path) && candidate == "\"placeholder\"") return true
        return false
    }

    private fun isApprovedNavigateExpression(expression: String): Boolean {
        val candidate = expression.trim()
        if (candidate in setOf("S2Routes.CALENDAR", "S2Routes.APPOINTMENT_CREATE", "S2Routes.APPOINTMENT_EDIT", "S2Routes.SETTINGS")) return true
        if (Regex("^S2Routes\\.(?:createAppointment|editAppointment)\\s*\\(.*\\)$").matches(candidate)) return true
        if (Regex("^S1Routes\\.[A-Z][A-Z0-9_]*$").matches(candidate)) return true
        if (Regex("^S1Routes\\.[a-z][A-Za-z0-9_]*\\s*\\(.*\\)$").matches(candidate)) return true
        return false
    }

    private fun ensureComposableRoutesUseS1Contracts(path: String, sourceWithoutComments: String) {
        require(!Regex("\\bcomposable\\s*<").containsMatchIn(sourceWithoutComments)) { "Unapproved product route: $path" }
        collectCalls(sourceWithoutComments, "composable").forEach { call ->
            require(!call.signature.contains('<')) { "Unapproved product route: $path" }
            val route = routeExpression(call.arguments, "route")
                ?: splitTopLevelArguments(call.arguments).firstOrNull()
                ?: ""
            require(isApprovedRouteExpression(path, route)) { "Unapproved product route: $path" }
        }
    }

    private fun ensureNavigationRoutesUseS1Contracts(path: String, sourceWithoutComments: String) {
        collectCalls(sourceWithoutComments, "navigation").forEach { call ->
            val route = routeExpression(call.arguments, "route")
                ?: splitTopLevelArguments(call.arguments).firstOrNull()
                ?: ""
            require(isApprovedRouteExpression(path, route)) { "Unapproved product route: $path" }
            routeExpression(call.arguments, "startDestination")?.let { start ->
                require(isApprovedRouteExpression(path, start)) { "Unapproved product route: $path" }
            }
        }
        collectCalls(sourceWithoutComments, "NavHost").forEach { call ->
            val start = routeExpression(call.arguments, "startDestination") ?: ""
            require(start.isNotEmpty() && isApprovedRouteExpression(path, start)) { "Unapproved product route: $path" }
        }
        collectCalls(sourceWithoutComments, "navigate").forEach { call ->
            val route = routeExpression(call.arguments, "route")
                ?: splitTopLevelArguments(call.arguments).firstOrNull()
                ?: ""
            require(route.isNotEmpty() && isApprovedNavigateExpression(route)) { "Unapproved product route: $path" }
        }
        require(!Regex("\\bnavDeepLink\\s*[({<]").containsMatchIn(sourceWithoutComments)) { "Unapproved product route: $path" }
        require(!Regex("\\bdeepLinks\\s*=").containsMatchIn(sourceWithoutComments)) { "Unapproved product route: $path" }
    }

    // S5-D02 / FR-020: allow only the three reviewed page-only static entries.
    private fun Element.hasExactAndroidAttributes(expected: Map<String, String>): Boolean {
        val attrs = (0 until attributes.length).map { attributes.item(it) }
            .filter { it.namespaceURI != javax.xml.XMLConstants.XMLNS_ATTRIBUTE_NS_URI }
        return attrs.size == expected.size && attrs.all {
            it.namespaceURI == MergedPrivacyInputs.ANDROID && expected[it.localName] == it.nodeValue
        }
    }
    private fun approvedShortcutMetadata(node: Element, source: Boolean = false): Boolean {
        val parent = node.parentNode as? Element ?: return false
        val owners = if (source) setOf(".MainActivity", "com.ignacioli.finecoach.MainActivity") else setOf("com.ignacioli.finecoach.MainActivity")
        return node.tagName == "meta-data" && parent.tagName == "activity" &&
            parent.getAttributeNS(MergedPrivacyInputs.ANDROID, "name") in owners &&
            MergedPrivacyInputs.children(node).isEmpty() && node.hasExactAndroidAttributes(mapOf(
                "name" to "android.app.shortcuts", "resource" to "@xml/shortcuts"))
    }
    private fun validateStaticShortcuts(path: String, source: String) {
        require(path.endsWith("/res/xml/shortcuts.xml") || path == "res/xml/shortcuts.xml" ||
            (path.contains("/privacyMergedResources/") && path.endsWith("/xml/shortcuts.xml"))) { "Unapproved shortcuts path: $path" }
        val root = MergedPrivacyInputs.parse(source)
        require(root.tagName == "shortcuts" && root.hasExactAndroidAttributes(emptyMap()))
        val entries = MergedPrivacyInputs.children(root)
        val pages = listOf("today", "startTraining", "continueTraining")
        val names = listOf("today", "start_training", "continue_training")
        require(entries.size == 3)
        entries.forEachIndexed { index, entry ->
            require(entry.tagName == "shortcut" && entry.hasExactAndroidAttributes(mapOf(
                "shortcutId" to pages[index], "enabled" to "true", "icon" to "@drawable/ic_shortcut_${names[index]}",
                "shortcutShortLabel" to "@string/shortcut_${names[index]}_title",
                "shortcutLongLabel" to "@string/shortcut_${names[index]}_title")))
            val intent = MergedPrivacyInputs.children(entry).single()
            require(intent.tagName == "intent" && intent.hasExactAndroidAttributes(mapOf(
                "action" to "com.ignacioli.finecoach.SYSTEM_ENTRY", "targetPackage" to "com.ignacioli.finecoach",
                "targetClass" to "com.ignacioli.finecoach.MainActivity")))
            val extra = MergedPrivacyInputs.children(intent).single()
            require(extra.tagName == "extra" && extra.hasExactAndroidAttributes(mapOf(
                "name" to "systemEntryPage", "value" to pages[index])) && MergedPrivacyInputs.children(extra).isEmpty())
        }
    }

    fun validateSource(path: String, source: String) {
        val sourceWithoutComments = stripCommentsPreservingStrings(source)
        if (path.substringAfterLast('/').equals("shortcuts.xml", ignoreCase = true)) {
            validateStaticShortcuts(path, source)
            return
        }
        val widgetOwner = listOf("TodayWidget.kt", "TodayWidgetReceiver.kt", "TodayWidgetRefresher.kt")
            .any { path.endsWith("/widget/$it") }
        val notificationOwner = path.contains("/notifications/") || path.endsWith("MainActivity.kt") || path.endsWith("AndroidManifest.xml")
        // S2-D01 + S5 Q14: the two approved reminder adapters may use idle exact alarms.
        val appointmentAlarmOwner = path.endsWith("/notifications/AppointmentReminders.kt") || path.endsWith("/notifications/RestNotifications.kt") || path.endsWith("AndroidManifest.xml")
        forbidden.forEach { (kind, pattern) ->
            if (kind == "static-shortcut" && path.endsWith("/AndroidManifest.xml") && sourceWithoutComments.contains("android.app.shortcuts")) {
                val manifest = MergedPrivacyInputs.parse(source)
                val nodes = manifest.getElementsByTagName("*")
                val entries = (0 until nodes.length).map { nodes.item(it) as Element }
                    .filter { it.getAttributeNS(MergedPrivacyInputs.ANDROID, "name") == "android.app.shortcuts" }
                require(entries.size == 1 && approvedShortcutMetadata(entries.single(), source = true)) { "Unapproved shortcut metadata: $path" }
                require(!pattern.containsMatchIn(sourceWithoutComments.replace("android.app.shortcuts", ""))) { "Unapproved static shortcut: $path" }
                return@forEach
            }
            val archiveOwner=path.contains("/core/archive/") || path.contains("/features/archiveexport/") || path.contains("/platform/files/")
            val archiveEntry=path.contains("/features/students/") || path.endsWith("/S1App.kt")
            val archiveImportOwner=path.contains("/core/archive/") || path.contains("/features/archiveimport/") || path.contains("/platform/files/")
            val archiveViewerOwner=path.contains("/features/viewer/") || path.endsWith("/S1App.kt")
            val passiveOpenOwner=path.endsWith("/MainActivity.kt") || path.endsWith("/AndroidManifest.xml")
            if(kind == "archive-export" && (archiveOwner || archiveEntry)) return@forEach
            if(kind == "container-codecs" && (archiveOwner || archiveImportOwner)) {
                val allowedCodecCalls = buildList {
                    if (path.contains("/core/archive/") || path.contains("/features/archiveexport/")) add("encode")
                    if (archiveImportOwner) add("decode")
                    add("decodePayload")
                    add("plaintext")
                }.joinToString("|")
                val calls=sourceWithoutComments.replace(Regex("""\bFcpaCodec\.(?:$allowedCodecCalls)\b"""),"")
                    .replace(Regex("""(?m)^import com\.ignacioli\.finecoach\.core\.interop\.fcpa\.FcpaCodec\s*$"""),"")
                require(!pattern.containsMatchIn(calls)) { "Unapproved archive codec use: $path" }
                return@forEach
            }

            val backupOwner = path.contains("/features/backup/") || path.contains("/features/settings/") || path.contains("/platform/files/")
            // S4 T012/T013: FCBK/FCPA codecs are approved only under core/interop/.
            if (kind == "container-codecs" && path.contains("/core/interop/")) return@forEach
            // S4 T021/T022 (S4-D07 precedent): storage backup mapping/restoration may use FCBK only.
            if (kind == "container-codecs" && path.contains("/storage/backup/")) {
                require(!Regex("\\bFcpaCodec\\b", RegexOption.IGNORE_CASE).containsMatchIn(sourceWithoutComments)) { "FCPA is not a backup codec: $path" }
                return@forEach
            }
            val shareOwner = listOf("/core/reporting/", "/features/share/", "/platform/files/").any(path::contains)
            val shareEntryOwner = path.contains("/features/session/") || path.contains("/features/history/") || path.endsWith("/S1App.kt")
            val shareInspected = when {
                shareOwner && kind == "containers-and-sharing" -> sourceWithoutComments.replace(Regex("""\b(?:ShareReport\w*|FileProvider|ACTION_SEND(?:_MULTIPLE)?)\b"""), "")
                (shareOwner || shareEntryOwner) && kind == "deferred-business-entry" -> sourceWithoutComments.replace(Regex("""\bShareReport(?:Screen|Route|Activity)\b"""), "")
                path.endsWith("/AndroidManifest.xml") && kind == "containers-and-sharing" -> sourceWithoutComments.replace("androidx.core.content.FileProvider", "")
                else -> sourceWithoutComments
            }
            val archiveInspected = if (kind == "archive-deferred") {
                var text = shareInspected
                if (archiveImportOwner || path.endsWith("/S1App.kt")) text = text.replace(Regex("""\bArchiveImport\w*\b""", RegexOption.IGNORE_CASE), "")
                if (archiveViewerOwner) text = text.replace(Regex("""\bArchiveViewer\w*\b"""), "")
                if (passiveOpenOwner) {
                    require(!Regex("""<data[^>]*fcbackup""", RegexOption.IGNORE_CASE).containsMatchIn(text)) { "fcbackup VIEW entry forbidden: $path" }
                    text = text.replace(Regex("""\bACTION_VIEW\b|android\.intent\.action\.VIEW|<data[^>]*fcarchive""", RegexOption.IGNORE_CASE), "")
                }
                text
            } else shareInspected
            val widgetInspected = when {
                // Glance AAR diagnostic string translations are text, not widget API calls.
                kind == "widgets" && path.contains("/privacyMergedResources/") && path.endsWith(".xml") -> archiveInspected.replace(
                    Regex("""<string\b[^>]*\bname="glance_error_layout_text"[^>]*>[\s\S]*?</string>"""), "").replace(
                    Regex("""<declare-styleable\s+name="GlanceAppWidget">\s*<attr\s+format="boolean"\s+name="glance_isTopLevelLayout"\s*/>\s*</declare-styleable>"""), "")

                kind == "widgets" && widgetOwner -> archiveInspected.replace(Regex("""\b(?:AppWidgetManager|GlanceAppWidget)\b|android\.appwidget"""), "")
                kind == "widgets" && path.endsWith("/AndroidManifest.xml") -> archiveInspected.replace("android.appwidget.action.APPWIDGET_UPDATE", "").replace("android.appwidget.provider", "")
                kind == "notifications" && path.endsWith("/widget/TodayWidgetRefresher.kt") -> archiveInspected.replace(Regex("""\bAlarmManager\b"""), "")
                else -> archiveInspected
            }
            val inspected = when {

                // S4 T023 / S4-D07: SAF backup entry only; sharing and archives stay forbidden.
                backupOwner && kind == "containers-and-sharing" -> archiveInspected.replace(Regex("\\b(?:ACTION_OPEN_DOCUMENT|ACTION_CREATE_DOCUMENT)\\b"), "")
                backupOwner && kind == "deferred-business-entry" -> archiveInspected.replace(Regex("\\bBackup(?:Screen|Route|Activity)\\b"), "")
                // S4 T012: frozen payload type names in interop strings are data, not sharing code.
                kind == "containers-and-sharing" && path.contains("/core/interop/") -> stripComments(source, stripStrings = true)
                kind == "notifications" && notificationOwner ->
                    sourceWithoutComments.replace(Regex("\\b(?:NotificationManager|NotificationChannel|AlarmManager|POST_NOTIFICATIONS)\\b"), "")
                else -> widgetInspected
            }
            val approved = if (appointmentAlarmOwner && kind in setOf("exact-alarms", "notifications"))
                inspected.replace(Regex("\\b(?:SCHEDULE_EXACT_ALARM|setExactAndAllowWhileIdle)\\b"), "") else inspected
            require(!pattern.containsMatchIn(approved)) { "$kind: $path" }
        }
        ensureComposableRoutesUseS1Contracts(path, sourceWithoutComments)
        ensureNavigationRoutesUseS1Contracts(path, sourceWithoutComments)
        // Extension members on S1Routes (in any file) would add route names outside the frozen object.
        require(!Regex("""\b(?:val|var|fun)\s+(?:<[^>]+>\s*)?S1Routes(?:\.Companion)?\.""").containsMatchIn(sourceWithoutComments)) {
            "S1Routes extension member: $path"
        }
    }
    // S5-D06: exact Glance 1.2.0 / WorkManager 2.7.1 contributions, not a package exemption.
    private val widgetLibraryActions = mapOf(
            "com.ignacioli.finecoach.widget.TodayWidgetReceiver" to setOf("android.appwidget.action.APPWIDGET_UPDATE"),
            "androidx.glance.appwidget.MyPackageReplacedReceiver" to setOf("android.intent.action.MY_PACKAGE_REPLACED"),
            "androidx.work.impl.background.systemalarm.ConstraintProxy\$BatteryChargingProxy" to setOf("android.intent.action.ACTION_POWER_CONNECTED", "android.intent.action.ACTION_POWER_DISCONNECTED"),
            "androidx.work.impl.background.systemalarm.ConstraintProxy\$BatteryNotLowProxy" to setOf("android.intent.action.BATTERY_OKAY", "android.intent.action.BATTERY_LOW"),
            "androidx.work.impl.background.systemalarm.ConstraintProxy\$StorageNotLowProxy" to setOf("android.intent.action.DEVICE_STORAGE_LOW", "android.intent.action.DEVICE_STORAGE_OK"),
            "androidx.work.impl.background.systemalarm.ConstraintProxy\$NetworkStateProxy" to setOf("android.net.conn.CONNECTIVITY_CHANGE"),
            "androidx.work.impl.background.systemalarm.RescheduleReceiver" to setOf("android.intent.action.BOOT_COMPLETED", "android.intent.action.TIME_SET", "android.intent.action.TIMEZONE_CHANGED"),
            "androidx.work.impl.background.systemalarm.ConstraintProxyUpdateReceiver" to setOf("androidx.work.impl.background.systemalarm.UpdateProxies"),
            "androidx.work.impl.diagnostics.DiagnosticsReceiver" to setOf("androidx.work.diagnostics.REQUEST_DIAGNOSTICS"),
    )
    fun validateManifest(manifest: Element) {
        fun Element.attr(name: String) = getAttributeNS(MergedPrivacyInputs.ANDROID, name)
        val nodes = manifest.getElementsByTagName("*")
        for (index in 0 until nodes.length) {
            val node = nodes.item(index) as Element
            require(!node.attr("name").contains("shortcuts", ignoreCase = true) || approvedShortcutMetadata(node)) { "Shortcut metadata/entry" }
            require(!Regex("actions\\.intent|com\\.google\\.android\\.actions", RegexOption.IGNORE_CASE)
                .containsMatchIn(node.attr("name"))) { "Assistant metadata/entry" }
            if (node.tagName == "intent-filter") {
                val parent = node.parentNode as Element
                val entries = MergedPrivacyInputs.children(node)
                val pairs = entries.map { it.tagName to it.attr("name") }
                when (parent.attr("name")) {
                    "com.ignacioli.finecoach.MainActivity" -> {
                        val isLauncher = pairs.size == 2 && pairs.toSet() == setOf(
                            "action" to "android.intent.action.MAIN", "category" to "android.intent.category.LAUNCHER")
                        val nonData = entries.filter { it.tagName != "data" }.map { it.tagName to it.attr("name") }.toSet()
                        val dataNodes = entries.filter { it.tagName == "data" }
                        val isFcarchiveView = nonData == setOf(
                            "action" to "android.intent.action.VIEW",
                            "category" to "android.intent.category.DEFAULT",
                            "category" to "android.intent.category.BROWSABLE",
                        ) && dataNodes.isNotEmpty() &&
                            dataNodes.all {
                                it.attr("scheme") in setOf("content", "file") &&
                                    it.attr("host") == "*" &&
                                    it.attr("pathPattern") == ".*\\\\.fcarchive" &&
                                    !it.attr("pathPattern").contains("fcbackup", ignoreCase = true) &&
                                    (it.attr("mimeType").isEmpty() || it.attr("mimeType") == "*/*")
                            }
                        require(isLauncher || isFcarchiveView) { "Unapproved MainActivity intent-filter" }
                    }
                    "androidx.profileinstaller.ProfileInstallReceiver" -> require(pairs.size == 1 &&
                        pairs.single().first == "action" && pairs.single().second in setOf(
                            "androidx.profileinstaller.action.INSTALL_PROFILE", "androidx.profileinstaller.action.SKIP_FILE",
                            "androidx.profileinstaller.action.SAVE_PROFILE", "androidx.profileinstaller.action.BENCHMARK_OPERATION"))
                    "com.ignacioli.finecoach.notifications.ReminderRescheduleReceiver" -> require(pairs.size == 4 && pairs.toSet() == setOf(
                        "action" to "android.intent.action.BOOT_COMPLETED", "action" to "android.intent.action.TIME_SET",
                        "action" to "android.intent.action.TIMEZONE_CHANGED", "action" to "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"))
                    else -> {
                        val expected = widgetLibraryActions[parent.attr("name")]
                        require(expected != null && pairs.size == expected.size && pairs.toSet() == expected.map { "action" to it }.toSet()) { "Unapproved system intent-filter" }
                    }


                }
            }
        }
        CapabilityPolicy.validate(manifest, if (manifest.getElementsByTagName("activity").let { activities ->
            (0 until activities.length).any { (activities.item(it) as Element).attr("name") == "androidx.activity.ComponentActivity" }
        }) "debug" else "release")
    }
}

class ScopeBoundaryTests {
    @Test fun widgetOwnersDoNotUnlockOtherWidgetsExactAlarmsOrNetworks() {
        val base = "main/java/com/ignacioli/finecoach/"
        ScopeBoundaryPolicy.validateSource(base + "widget/TodayWidget.kt", "import android.appwidget.AppWidgetManager\nGlanceAppWidget()")
        ScopeBoundaryPolicy.validateSource(base + "widget/TodayWidgetRefresher.kt", "AlarmManager.RTC_WAKEUP")
        for (path in listOf(base + "features/Probe.kt", base + "widget/OtherWidget.kt")) {
            assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource(path, "AppWidgetManager") }
        }
        assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource(base + "widget/TodayWidgetRefresher.kt", "alarms.setExact(0, at, op)") }
        val valuesPath = "build/privacyMergedResources/debug/values-ro/values-ro.xml"
        ScopeBoundaryPolicy.validateSource(valuesPath, """<string name="glance_error_layout_text">GlanceAppWidget</string>""")
        assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource(valuesPath, """<string name="unapproved">GlanceAppWidget</string>""") }
        ScopeBoundaryPolicy.validateSource(valuesPath, """<declare-styleable name="GlanceAppWidget"><attr format="boolean" name="glance_isTopLevelLayout"/></declare-styleable>""")
        assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource(valuesPath, """<declare-styleable name="GlanceAppWidget"><attr name="unapproved"/></declare-styleable>""") }
        for (variant in MergedPrivacyInputs.variants) {
            val manifest = MergedPrivacyInputs.manifest(variant)
            val actions = manifest.getElementsByTagName("action")
            val update = (0 until actions.length).map { actions.item(it) as Element }
                .single { it.getAttributeNS(MergedPrivacyInputs.ANDROID, "name") == "android.appwidget.action.APPWIDGET_UPDATE" }
            update.setAttributeNS(MergedPrivacyInputs.ANDROID, "android:name", "fictional.UNAPPROVED")
            assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateManifest(manifest) }
        }
    }
    @Test fun allProductionSourcesAndMergedResourcesStayInsideS1Boundary() {
        val src = File(MergedPrivacyInputs.property("sourceRoot"))
        val roots = src.listFiles().orEmpty().filter { it.isDirectory && it.name !in setOf("test", "androidTest") } +
            MergedPrivacyInputs.variants.map { File(MergedPrivacyInputs.property("resources.$it")) }
        val files = roots.flatMap { root ->
            require(root.isDirectory)
            root.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java", "xml") }.toList()
        }
        assertTrue(files.isNotEmpty())
        files.forEach { ScopeBoundaryPolicy.validateSource(it.invariantSeparatorsPath, it.readText()) }
    }
    @Test fun bothMergedManifestsHaveOnlyShellAndApprovedLibraryEntries() {
        MergedPrivacyInputs.variants.forEach { ScopeBoundaryPolicy.validateManifest(MergedPrivacyInputs.manifest(it)) }
    }
    @Test fun onlyApprovedRestAdapterMayUseIdleExactAlarm() {
        val owner = "main/java/com/ignacioli/finecoach/notifications/RestNotifications.kt"
        ScopeBoundaryPolicy.validateSource(owner, "alarms.setExactAndAllowWhileIdle(type, at, operation)")
        assertThrows(IllegalArgumentException::class.java) {
            ScopeBoundaryPolicy.validateSource("main/java/fictional/Unapproved.kt", "alarms.setExactAndAllowWhileIdle(type, at, operation)")
        }
        for (call in listOf("USE_EXACT_ALARM", "alarms.setExact(type, at, operation)", "alarms.setAlarmClock(info, operation)")) {
            assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource(owner, call) }
        }
    }
    @Test fun approvedStaticShortcutsRejectPagePayloadTargetIconAndOwnerDrift() {
        val app = File(requireNotNull(System.getProperty("finecoach.storageProjectDirectory")))
        val source = File(app, "src/main/res/xml/shortcuts.xml").readText()
        ScopeBoundaryPolicy.validateSource("res/xml/shortcuts.xml", source)
        for (bad in listOf(
            source.replace("targetPackage=\"com.ignacioli.finecoach\"", "targetPackage=\"fictional.other\""),
            source.replace("ic_shortcut_today", "ic_ms_calendar_month"),
            source.replace("android:value=\"continueTraining\"", "android:value=\"session\""),
            source.replace("</intent>", "<extra android:name=\"studentName\" android:value=\"虚构\" /></intent>"),
            source.replace("</shortcuts>", "<shortcut android:shortcutId=\"fictional\" /></shortcuts>"),
        )) assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("res/xml/shortcuts.xml", bad) }
        assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("res/xml/fictional.xml", source) }
        mutateManifest("<meta-data android:name=\"android.app.shortcuts\" android:resource=\"@xml/shortcuts\" />")
    }

    @Test fun rejectsStaticShortcutResource() = reject("<shortcuts><shortcut /></shortcuts>")
    @Test fun rejectsShortcutFileEvenWhenEmpty() {
        assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("res/xml/shortcuts.xml", "<resources />") }
    }
    @Test fun rejectsDynamicShortcutRegistrationIncludingCompatAndAliases() {
        listOf("ShortcutManager", "ShortcutInfo.Builder", "ShortcutManagerCompat.pushDynamicShortcut()",
            "setDynamicShortcuts(items)", "addDynamicShortcuts(items)", "import android.content.pm.ShortcutManager as FictionalManager")
            .forEach(::reject)
    }
    @Test fun rejectsPinnedShortcutRegistration() {
        listOf("requestPinShortcut(item, callback)", "createShortcutResultIntent(item)", "ACTION_CREATE_SHORTCUT", "INSTALL_SHORTCUT").forEach(::reject)
    }
    @Test fun rejectsShortcutMetadataInMergedManifest() = mutateManifest("<meta-data android:name=\"android.app.shortcuts\" android:resource=\"@xml/fictional\" />")
    @Test fun rejectsDedicatedIntentFilter() = mutateManifest("<intent-filter><action android:name=\"fictional.START_SESSION\" /></intent-filter>", activity = true)
    @Test fun rejectsAssistantAndAppActionsSourceAndMetadata() {
        listOf("<capability android:name=\"actions.intent.START_EXERCISE\" />", "<capability-binding />", "<app-actions />",
            "VoiceInteractionService", "AppActions", "com.google.android.actions").forEach(::reject)
        mutateManifest("<meta-data android:name=\"com.google.android.actions\" android:resource=\"@xml/fictional\" />")
    }
    @Test fun rejectsDeferredS2ToS5RoutesIncludingIndirectRegistration() {
        listOf("appointment", "trend", "backup", "archive", "shareReport", "widget").forEach { reject("composable(\"$it\") {}") }
        reject("composable(/*x*/ \"appointment\") {}")
        reject("val q='\"'; val p='\\''; val b='\\\\'; val s=\"//\"; composable(\"appointment\") {}")
        reject("composable(route = fictionalRoute) {}")
        reject("composable<FictionalRoute> {}")
    }
    @Test fun allowsApprovedS1RouteConstantsOnly() {
        ScopeBoundaryPolicy.validateSource("FictionalNav.kt", "composable(S1Routes.TODAY) {}")
        listOf("CALENDAR", "APPOINTMENT_CREATE", "APPOINTMENT_EDIT").forEach {
            ScopeBoundaryPolicy.validateSource("FictionalNav.kt", "composable(S2Routes.$it) {}")
        }
        reject("composable(S2Routes.BACKUP) {}")
        reject("navigate(S2Routes.backup())")
        ScopeBoundaryPolicy.validateSource(
            "FictionalNav.kt",
            "composable(route = S1Routes.STUDENT_DETAIL, arguments = fictionalArguments) {}",
        )
    }
    @Test fun rejectsDeferredCapabilitiesAndContainerCodecs() {
        listOf(
            "NotificationManager",
            "NotificationChannel",
            "NotificationCompat",
            "AlarmManager",
            "POST_NOTIFICATIONS",
            "SCHEDULE_EXACT_ALARM",
            "USE_EXACT_ALARM",
            "AppWidgetProvider",
            "GlanceAppWidget",
            "RemoteViews",
            "LiveActivity",
            "BackupFileCodec",
            "ArchiveFileCodec",
            "ShareReport",
            "FileProvider",
            "ACTION_SEND",
            "ACTION_OPEN_DOCUMENT",
            "ACTION_CREATE_DOCUMENT",
            "TrendRoute",
        ).forEach(::reject)
    }
    @Test fun approvedBackupPathsAllowSafAndBackupEntryOnly() {
        for(dir in listOf("features/backup", "features/settings", "platform/files")) {
            val path="main/java/com/ignacioli/finecoach/$dir/Fictional.kt"
            ScopeBoundaryPolicy.validateSource(path,"ACTION_OPEN_DOCUMENT ACTION_CREATE_DOCUMENT BackupScreen BackupRoute BackupActivity")
            for(name in (if (dir == "platform/files") emptyList() else listOf("ShareReport", "FileProvider", "ACTION_SEND", "ACTION_SEND_MULTIPLE")) + listOf("ArchiveScreen", "ArchiveRoute", "TrendScreen", "FcpaCodec", "BackupFileCodec")) {
                assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource(path,name) }
            }
        }
        for(name in listOf("ACTION_OPEN_DOCUMENT", "ACTION_CREATE_DOCUMENT", "BackupScreen")) {
            assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("main/java/com/ignacioli/finecoach/features/students/Fictional.kt",name) }
        }
    }
    @Test fun sharingExceptionsRemainConfinedAndNeverAllowArchives() {
        for (dir in listOf("core/reporting", "features/share", "platform/files")) {
            val path="main/java/com/ignacioli/finecoach/$dir/Fictional.kt"
            ScopeBoundaryPolicy.validateSource(path,"ShareReport FileProvider ACTION_SEND ACTION_SEND_MULTIPLE ShareReportScreen")
            for (name in listOf("ArchiveScreen", "ArchiveRoute", "ArchiveFileCodec", "FcpaCodec", "TrendScreen"))
                assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource(path,name) }
        }
        for (dir in listOf("features/students", "features/session", "features/history")) {
            val path="main/java/com/ignacioli/finecoach/$dir/Fictional.kt"
            for (name in listOf("FileProvider", "ACTION_SEND", "ArchiveScreen"))
                assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource(path,name) }
        }
        for (dir in listOf("features/session", "features/history")) ScopeBoundaryPolicy.validateSource("main/java/com/ignacioli/finecoach/$dir/Fictional.kt","ShareReportRoute")
    }
    @Test fun backupStorageAllowsOnlyFcbkAndKeepsSharingAndUiForbidden() {
        val path = "main/java/com/ignacioli/finecoach/storage/backup/FictionalMapper.kt"
        ScopeBoundaryPolicy.validateSource(path, "FcbkCodec.decode(bytes, password)")
        listOf("FcpaCodec", "ShareReport", "FileProvider", "ACTION_SEND", "BackupScreen", "ACTION_OPEN_DOCUMENT").forEach { identifier ->
            assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource(path, identifier) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            ScopeBoundaryPolicy.validateSource("main/java/com/ignacioli/finecoach/storage/Fictional.kt", "FcbkCodec")
        }
    }
    @Test fun interopSchemaStringsAreDataButSharingIdentifiersRemainForbidden() {
        val interopPath = "main/java/com/ignacioli/finecoach/core/interop/FictionalSchema.kt"
        val rawQuote = "\"\"\""
        listOf("val type = \"ShareReport\"", "val type = ${rawQuote}ShareReport\n$rawQuote",
            "val type = \"\\\"ShareReport\\\"\"").forEach { source ->
            ScopeBoundaryPolicy.validateSource(interopPath, source)
            assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("Fictional.kt", source) }
        }
        listOf("FileProvider", "ACTION_SEND", "ACTION_SEND_MULTIPLE", "ACTION_OPEN_DOCUMENT", "ACTION_CREATE_DOCUMENT",
            "ShareReport", "BackupFileCodec", "ArchiveFileCodec").forEach { identifier ->
            listOf(identifier, "val type = \"ShareReport\"; $identifier", "val quote = '\"'; $identifier").forEach { source ->
                assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource(interopPath, source) }
            }
        }
        // Other rules keep scanning strings even inside core/interop/.
        listOf("ShareReportScreen", "ACTION_CREATE_SHORTCUT").forEach { identifier ->
            assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource(interopPath, "\"$identifier\"") }
        }
        listOf("FcbkCodec", "FcpaCodec").forEach { codec ->
            ScopeBoundaryPolicy.validateSource(interopPath, codec)
            reject(codec)
        }
    }
    @Test fun interopStringTemplatesKeepExecutableSharingIdentifiers() {
        val path = "main/java/com/ignacioli/finecoach/core/interop/FictionalSchema.kt"
        val dollar = '$'
        listOf("\"", "\"\"\"").forEach { quote ->
            listOf("${dollar}{FileProvider}", "${dollar}{ACTION_SEND}", "${dollar}ACTION_SEND",
                "${dollar}{run { ACTION_SEND }}", "${dollar}{\"${dollar}ACTION_SEND\"}",
                "${dollar}{/* ignored } */ FileProvider}").forEach { template ->
                assertThrows(template, IllegalArgumentException::class.java) {
                    ScopeBoundaryPolicy.validateSource(path, "val text = $quote$template$quote")
                }
            }
            listOf("${dollar}{\"ShareReport\"}", "${dollar}{/* FileProvider */ allowed}",
                "${dollar}allowed FileProvider").forEach { template ->
                ScopeBoundaryPolicy.validateSource(path, "val text = $quote$template$quote")
            }
        }
        ScopeBoundaryPolicy.validateSource(path, "val text = \"\\${dollar}ACTION_SEND\"")
        // A raw string does not use backslash escaping for interpolation.
        assertThrows(IllegalArgumentException::class.java) {
            ScopeBoundaryPolicy.validateSource(path, "val text = \"\"\"\\${dollar}ACTION_SEND\"\"\"")
        }
    }
    @Test fun routesAreFrozenToS1Whitelist() {
        val sourceRoot = File(MergedPrivacyInputs.property("sourceRoot"))
        val routesFile = File(sourceRoot, "main/java/com/ignacioli/finecoach/navigation/S1Routes.kt")
        assertTrue(routesFile.path, routesFile.isFile)
        val source = routesFile.readText()
        assertS1RoutesMembersAreFrozen(source)

        val expectedConstants = frozenS1RouteConstants()
        expectedConstants.filterKeys { !it.startsWith("ARG_") }.values.forEach { route ->
            ApprovedRouteContent.validate(route)
        }

        assertThrows(IllegalArgumentException::class.java) {
            assertS1RoutesMembersAreFrozen(insertMemberBeforeClosingBrace(source, "var S2 = \"appointment\""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            assertS1RoutesMembersAreFrozen(insertMemberBeforeClosingBrace(source, "@JvmField val S3 = \"trend\""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            assertS1RoutesMembersAreFrozen(insertMemberBeforeClosingBrace(source, "object Nested { const val X = \"backup\" }"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            assertS1RoutesMembersAreFrozen(insertMemberBeforeClosingBrace(source, "companion object { const val X = \"archive\" }"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            assertS1RoutesMembersAreFrozen(insertMemberBeforeClosingBrace(source, "private companion object Hidden { const val X = \"widget\" }"))
        }
    }

    @Test fun routeContentAllowlistRejectsUnregisteredValues() {
        ApprovedRouteContent.exceptions.values.flatten().forEach(ApprovedRouteContent::validate)
        listOf("students/{\$ARG_STUDENT_ID}/trends/extra", "students/{\$ARG_STUDENT_ID}/trend",
            "appointments/create/{date}/student/{\$ARG_STUDENT_ID}/extra", "backup", "archive", "share", "widget").forEach { route ->
            assertThrows(IllegalArgumentException::class.java) { ApprovedRouteContent.validate(route) }
        }
    }
    @Test fun rejectsS1RoutesExtensionMembersInAnyFile() {
        reject("val S1Routes.APPOINTMENTS: String get() = \"appointment\"")
        reject("fun S1Routes.trend(): String = \"trend\"")
        reject("val S1Routes.Companion.X get() = \"backup\"")
        ScopeBoundaryPolicy.validateSource("FictionalNav.kt", "val route = S1Routes.TODAY")
    }
    @Test fun rejectsDeepLinkRegistration() {
        reject("navDeepLink { uriPattern = \"finecoach://session\" }")
        reject("composable(route = S1Routes.TODAY, deepLinks = fictionalLinks) {}")
        reject("navigate(\"appointment\")")
        reject("navigate(route = \"appointment\")")
    }
    @Test fun commentStripperKeepsDoubleSlashInsideStrings() {
        val stripped = ScopeBoundaryPolicy.stripCommentsPreservingStrings(
            "val route = \"finecoach://session\"\n// remove me\nval end = 1",
        )
        assertTrue(stripped.contains("\"finecoach://session\""))
        assertFalse(stripped.contains("remove me"))
        assertTrue(stripped.contains("val end = 1"))
    }
    @Test fun commentStripperKeepsBlockMarkersInsideStrings() {
        val stripped = ScopeBoundaryPolicy.stripCommentsPreservingStrings(
            "val marker = \"/*keep*/\"\n/* remove this */\nval end = 2",
        )
        assertTrue(stripped.contains("\"/*keep*/\""))
        assertFalse(stripped.contains("remove this"))
        assertTrue(stripped.contains("val end = 2"))
    }
    @Test fun commentStripperKeepsEscapedQuotesInStrings() {
        val stripped = ScopeBoundaryPolicy.stripCommentsPreservingStrings(
            "val text = \"\\\"quoted\\\" // keep\"\n// drop",
        )
        assertTrue(stripped.contains("\"\\\"quoted\\\" // keep\""))
        assertFalse(stripped.contains("drop"))
    }
    @Test fun genericComponentDemonstrationDoesNotBecomeABusinessEntry() {
        ScopeBoundaryPolicy.validateSource("FictionalCatalog.kt", "BasicText(\"预约 / 备份 / 学员\")")
        ScopeBoundaryPolicy.validateSource("MainActivity.kt", "composable(\"placeholder\") {}")
    }

    private fun frozenS1RouteConstants(): Map<String, String> = mapOf(
        "ARG_STUDENT_ID" to "studentID",
        "ARG_PACKAGE_ID" to "coursePackageID",
        "ARG_SESSION_ID" to "sessionID",
        "ARG_TEMPLATE_ID" to "templateID",
        "TODAY" to "today",
        "STUDENTS" to "students",
        "STUDENT_CREATE" to "students/create",
        "STUDENT_DETAIL" to "students/{\$ARG_STUDENT_ID}",
        "STUDENT_EDIT" to "students/{\$ARG_STUDENT_ID}/edit",
        "STUDENT_PACKAGES" to "students/{\$ARG_STUDENT_ID}/packages",
        "STUDENT_HISTORY" to "students/{\$ARG_STUDENT_ID}/history",
        "STUDENT_TRENDS" to "students/{\$ARG_STUDENT_ID}/trends",
        "STUDENT_BODY" to "students/{\$ARG_STUDENT_ID}/body",
        "PACKAGE_DETAIL" to "packages/{\$ARG_PACKAGE_ID}",
        "SESSION_ACTIVE" to "session/{\$ARG_SESSION_ID}",
        // T020 fix1: owner-approved student title entry for coach resources.
        "RESOURCE_HUB" to "resources",
        "TEMPLATES" to "templates",
        "TEMPLATE_DETAIL" to "templates/{\$ARG_TEMPLATE_ID}",
        "EXERCISES" to "exercises",
        "HISTORY_DETAIL" to "history/{\$ARG_SESSION_ID}",
        "INSIGHTS" to "insights",
        "INSIGHT_APPOINTMENT" to "appointments/create/{date}/student/{\$ARG_STUDENT_ID}",
        "INSIGHT_TREND" to "students/{\$ARG_STUDENT_ID}/trends/{exerciseID}",
    )

    private fun assertS1RoutesMembersAreFrozen(source: String) {
        val stripped = ScopeBoundaryPolicy.stripCommentsPreservingStrings(source)
        val constants = Regex(
            """(?m)^\s*(?:@[A-Za-z_][A-Za-z0-9_.]*(?:\([^)]*\))?\s+)*(?:[A-Za-z_][A-Za-z0-9_]*\s+)*const\s+val\s+([A-Z][A-Z0-9_]*)\s*=\s*"([^"]+)"""",
        ).findAll(stripped).map { it.groupValues[1] to it.groupValues[2] }.toMap()
        assertEquals(frozenS1RouteConstants(), constants)

        val body = stripped.substringAfter("object S1Routes").substringAfter('{').substringBeforeLast('}')
        val declarations = collectTopLevelRouteDeclarations(body)
        val expectedDeclarations = buildSet {
            frozenS1RouteConstants().keys.forEach { add("const val:$it") }
            add("val:allPatterns")
            addAll(
                setOf(
                    "fun:studentDetail",
                    "fun:studentEdit",
                    "fun:studentPackages",
                    "fun:studentHistory",
                    "fun:studentTrends",
                    "fun:studentBody",
                    "fun:insightTrend",
                    "fun:insightAppointment",
                    "fun:packageDetail",
                    "fun:activeSession",
                    "fun:templateDetail",
                    "fun:historyDetail",
                ),
            )
        }
        require(declarations == expectedDeclarations) {
            "S1Routes members drifted: expected=$expectedDeclarations actual=$declarations"
        }
    }

    private fun collectTopLevelRouteDeclarations(objectBody: String): Set<String> {
        val declarations = linkedSetOf<String>()
        var braceDepth = 0
        objectBody.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (braceDepth == 0 && trimmed.isNotEmpty()) {
                parseTopLevelRouteDeclaration(trimmed)?.let { (kind, name) ->
                    declarations += "$kind:$name"
                }
            }
            braceDepth += braceDeltaOutsideLiterals(rawLine)
            require(braceDepth >= 0) { "S1Routes parse failed: invalid brace depth" }
        }
        require(braceDepth == 0) { "S1Routes parse failed: unbalanced braces" }
        return declarations
    }

    private fun parseTopLevelRouteDeclaration(line: String): Pair<String, String>? {
        val kindMatch = Regex(
            """^(?:@[A-Za-z_][A-Za-z0-9_.]*(?:\([^)]*\))?\s+)*(?:(?:public|private|internal|protected|open|final|abstract|override|inline|data|sealed|value|suspend|tailrec|external|operator|infix|lateinit|const|companion|enum|annotation|inner|fun)\s+)*(val|var|fun|object|class|interface|typealias)\b""",
        ).find(line) ?: return null
        val kind = kindMatch.groupValues[1]
        val prefix = line.substring(0, kindMatch.range.last + 1)
        val declarationKind = if (kind == "val" && Regex("""\bconst\b""").containsMatchIn(prefix)) "const val" else kind
        val name = when (kind) {
            "fun" -> Regex("""\bfun\s+(?:<[^>]+>\s*)?([A-Za-z_][A-Za-z0-9_]*)\b""").find(line)?.groupValues?.get(1)
            else -> Regex("""\b(?:val|var|object|class|interface|typealias)\s+([A-Za-z_][A-Za-z0-9_]*)\b""")
                .find(line)?.groupValues?.get(1)
                ?: if (kind == "object" && Regex("""\bcompanion\s+object\b""").containsMatchIn(line)) "Companion" else null
        } ?: return null
        return declarationKind to name
    }

    private fun braceDeltaOutsideLiterals(line: String): Int {
        var delta = 0
        var inString = false
        var inChar = false
        var escaped = false
        line.forEach { ch ->
            when {
                inString -> {
                    if (!escaped && ch == '"') inString = false
                    escaped = ch == '\\' && !escaped
                    if (ch != '\\') escaped = false
                }
                inChar -> {
                    if (!escaped && ch == '\'') inChar = false
                    escaped = ch == '\\' && !escaped
                    if (ch != '\\') escaped = false
                }
                ch == '"' -> inString = true
                ch == '\'' -> inChar = true
                ch == '{' -> delta += 1
                ch == '}' -> delta -= 1
            }
        }
        return delta
    }

    private fun insertMemberBeforeClosingBrace(source: String, member: String): String {
        val closing = source.lastIndexOf('}')
        require(closing > 0) { "Invalid S1Routes source for mutation test" }
        return source.substring(0, closing) + "    $member\n" + source.substring(closing)
    }

    private fun reject(source: String) {
        assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("fictional.kt", source) }
    }
    private fun mutateManifest(xml: String, activity: Boolean = false) {
        val manifest = MergedPrivacyInputs.manifest("debug")
        val parent = manifest.getElementsByTagName(if (activity) "activity" else "application").item(0)
        val fragment = MergedPrivacyInputs.parse("<root xmlns:android=\"${MergedPrivacyInputs.ANDROID}\">$xml</root>")
        parent.appendChild(manifest.ownerDocument.importNode(fragment.firstChild, true))
        assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateManifest(manifest) }
    }
}

/** Only the approved S3 destinations may contain these otherwise deferred route words. */
private object ApprovedRouteContent {
    val exceptions = mapOf(
        "appointment" to setOf("appointments/create/{date}/student/{\$ARG_STUDENT_ID}"),
        "trend" to setOf("students/{\$ARG_STUDENT_ID}/trends", "students/{\$ARG_STUDENT_ID}/trends/{exerciseID}"),
    )
    fun validate(route: String) {
        for (word in listOf("appointment", "trend", "backup", "archive", "share", "widget")) {
            require(!route.contains(word, ignoreCase = true) || route in exceptions[word].orEmpty()) { "Unapproved route content" }
        }
    }
}

// fictional-data: policy snippets contain no user data.
class ArchiveExportScopeTests {
    @Test fun archiveExportImportViewerAndPassiveOpenExceptionsAreConfinedAndRejectMisuse() {
        val root="main/java/com/ignacioli/finecoach/"
        for(dir in listOf("core/archive","features/archiveexport","platform/files","features/students")) {
            ScopeBoundaryPolicy.validateSource("$root$dir/Fictional.kt","ArchiveExportState ArchiveExportScreen")
            for(token in listOf("ArchiveViewerScreen","ACTION_VIEW","android.intent.action.VIEW")) {
                assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("$root$dir/Fictional.kt",token) }
            }
        }
        for(dir in listOf("core/archive","features/archiveimport","platform/files")) {
            ScopeBoundaryPolicy.validateSource("$root$dir/Fictional.kt","ArchiveImportState FcpaCodec.decode(bytes,password)")
            for(token in listOf("ArchiveViewerScreen","ACTION_VIEW","android.intent.action.VIEW","BackupFileCodec","FcbkCodec")) {
                assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("$root$dir/Fictional.kt",token) }
            }
        }
        for(dir in listOf("features/archiveexport","features/students","features/history","features/backup")) {
            assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("$root$dir/Fictional.kt","ArchiveImportState") }
            assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("$root$dir/Fictional.kt","FcpaCodec.decode(bytes,password)") }
        }
        for(dir in listOf("features/viewer")) {
            ScopeBoundaryPolicy.validateSource("$root$dir/Fictional.kt","ArchiveViewerScreen")
            for(token in listOf("FcpaCodec.decode(bytes,password)","ACTION_VIEW","BackupFileCodec")) {
                assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("$root$dir/Fictional.kt",token) }
            }
        }
        ScopeBoundaryPolicy.validateSource("${root}S1App.kt","ArchiveImportState ArchiveViewerScreen")
        assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("${root}S1App.kt","ACTION_VIEW") }
        assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("${root}S1App.kt","FcpaCodec.decode(bytes,password)") }
        ScopeBoundaryPolicy.validateSource("${root}MainActivity.kt","Intent.ACTION_VIEW")
        ScopeBoundaryPolicy.validateSource("main/AndroidManifest.xml","""<action android:name="android.intent.action.VIEW" /><data android:scheme="content" android:host="*" android:pathPattern=".*\\.fcarchive" />""")
        assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("main/AndroidManifest.xml","""<action android:name="android.intent.action.VIEW" /><data android:scheme="content" android:host="*" android:pathPattern=".*\\.fcbackup" />""") }
        assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("${root}features/history/Fictional.kt","ArchiveExportScreen") }
        assertThrows(IllegalArgumentException::class.java) { ScopeBoundaryPolicy.validateSource("${root}features/students/Fictional.kt","ArchiveViewerScreen") }
    }

    @Test fun viewerModeStaysIsolatedFromCoachWriteUseCasesAndRepositories() {
        val srcRoot = File(MergedPrivacyInputs.property("sourceRoot"))
        val viewerDir = File(srcRoot, "main/java/com/ignacioli/finecoach/features/viewer")
        val files = viewerDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue(files.isNotEmpty())
        val forbidden = Regex(
            """\b(?:\w*(?:UseCases|Repository|Dao)|FineCoachDatabase|S1AppGraph|S1Routes|ShareReport\w*|Backup\w*|ArchiveExport\w*|ArchiveImport\w*)\b""",
        )
        files.forEach { file ->
            val cleaned = ScopeBoundaryPolicy.stripCommentsPreservingStrings(file.readText())
            val hits = forbidden.findAll(cleaned).map { it.value }.toList()
            assertEquals("Viewer source ${file.name} must not reference Coach/Share/Backup/Export/Import types", emptyList<String>(), hits)
        }
    }
}
