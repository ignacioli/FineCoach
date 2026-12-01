package com.ignacioli.finecoach.core.interop.fcbk

import com.ignacioli.finecoach.core.interop.canonical.*
import java.text.Normalizer

/** Codable field shapes from payload-schema §3/§4, not domain constructor preconditions.
 * Unknown fields are ignored. Optional null/defaults match decodeIfPresent. In particular,
 * synthesized LocalDate/LocalTime and recurrence values do not run domain constructors.
 */
internal object FcbkWireSchema {
    private val sections = listOf("", "BackupManifest", "Student", "ExerciseCatalogItem", "ExercisePreference", "ExerciseNameClaim", "BackupSessionRecord", "BackupShareReportRecord", "BackupSettingRecord", "Appointment", "RecurrenceSeries", "CoursePackage", "CreditAdjustment", "BackupTemplateRecord", "SessionSection", "BodyMetricDefinition", "BodyMeasurement")
    private val fields = mapOf(
        "BackupManifest" to "payloadSchemaVersion:UInt16 studentCount:Int exerciseCount:Int sessionCount:Int sessionExerciseCount:Int setCount:Int reportCount:Int settingCount:Int appointmentCount:Int? recurrenceSeriesCount:Int? coursePackageCount:Int? creditAdjustmentCount:Int? trainingTemplateCount:Int? templateExerciseCount:Int? sessionSectionCount:Int? bodyMetricCount:Int? bodyMeasurementCount:Int? recordCount:UInt64",
        "Student" to "id:StableUUID displayName:NormalizedName sex:StudentSex trainingGoal:ValidatedText? injuryNotes:ValidatedText? privateCoachNote:ValidatedText? phone:ValidatedText? wechatID:ValidatedText? lifecycle:StudentLifecycle createdAtUTC:Date updatedAtUTC:Date",
        "ExerciseCatalogItem" to "id:StableExerciseID kind:ExerciseKind canonicalName:NormalizedName recordMode:RecordMode metadataVersion:String lifecycle:ExerciseLifecycle isRetired:Bool? provenanceRef:String? createdAtUTC:Date updatedAtUTC:Date",
        "ExercisePreference" to "exerciseID:StableExerciseID alias:NormalizedName? isFavorite:Bool isHidden:Bool isAssisted:Bool isUnilateral:Bool?",
        "ExerciseNameClaim" to "normalizedName:String ownerKind:ExerciseSourceKind ownerID:StableExerciseID scope:ExerciseClaimScope",
        "BackupSessionRecord" to "session:Session appointmentID:StableUUID?",
        "Session" to "id:StableUUID studentID:StableUUID state:SessionState startedAtUTC:Date lastCheckpointUTC:Date elapsedSeconds:DecimalValue interruptionStartedAtUTC:Date? durationNeedsReview:Bool coachAdjustedDurationSeconds:DecimalValue? trainingFocus:[BodyPart] studentFacingSummary:ValidatedText? privateCoachNote:ValidatedText? revision:UInt64 createdAtUTC:Date updatedAtUTC:Date completedAtUTC:Date? exercises:[SessionExercise]",
        "SessionExercise" to "id:StableUUID sessionID:StableUUID orderIndex:UInt32 sourceKind:ExerciseSourceKind sourceID:StableExerciseID? displayNameSnapshot:NormalizedName recordModeSnapshot:RecordMode actionPrivateNote:ValidatedText? sectionID:StableUUID? sets:[TrainingSet]",
        "TrainingSet" to "id:StableUUID sessionExerciseID:StableUUID orderIndex:UInt32 state:SetRecordingState recordMode:RecordMode weightValue:DecimalValue? repetitionCount:DecimalValue? durationSeconds:DecimalValue? unit:MeasurementUnit side:SetSide leftValue:DecimalValue? rightValue:DecimalValue? distanceValue:DecimalValue? speedValue:DecimalValue? resistanceValue:DecimalValue? createdAtUTC:Date updatedAtUTC:Date completedAtUTC:Date?",
        "BackupShareReportRecord" to "report:ShareReport modules:ShareReportModuleSelection?",
        "ShareReport" to "id:StableUUID sessionID:StableUUID generatedForRevision:UInt64 freshness:ShareReportFreshness createdAtUTC:Date handedToSystemAtUTC:Date?",
        "ShareReportModuleSelection" to "includeStudentDisplayName:Bool studentDisplayNameOverride:String? includeDate:Bool includeExercisesAndSets:Bool includeDuration:Bool includeTrainingFocus:Bool includeStudentFacingSummary:Bool includeTrainingVolume:Bool",
        "BackupSettingRecord" to "key:String typedValue:String schemaVersion:Int64",
        "Appointment" to "id:StableUUID studentID:StableUUID seriesID:StableUUID? date:LocalDate startTime:LocalTime durationMinutes:Int status:AppointmentStatus absentCreditChoice:AbsentCreditChoice? cancellationReason:ValidatedText? isDetachedException:Bool reminderEnabled:Bool reminderLeadMinutes:ReminderLeadMinutes? linkedSessionID:StableUUID? trainingFocus:[BodyPart] createdAtUTC:Date updatedAtUTC:Date",
        "RecurrenceSeries" to "id:StableUUID studentID:StableUUID intervalDays:RecurrenceInterval termination:RecurrenceTermination defaultStartTime:LocalTime defaultDurationMinutes:Int defaultReminderEnabled:Bool defaultReminderLeadMinutes:ReminderLeadMinutes? status:RecurrenceSeriesStatus createdAtUTC:Date updatedAtUTC:Date",
        "CoursePackage" to "id:StableUUID studentID:StableUUID name:ValidatedText? totalCredits:Int remainingCreditsCache:Int startDate:LocalDate? endDate:LocalDate? status:CoursePackageStatus createdAtUTC:Date updatedAtUTC:Date",
        "CreditAdjustment" to "id:StableUUID packageID:StableUUID direction:CreditDirection amount:Int reasonKind:CreditReasonKind reasonText:ValidatedText? linkedSessionID:StableUUID? linkedAppointmentID:StableUUID? sourceEventKey:String createdAtUTC:Date",
        "BackupTemplateRecord" to "template:TrainingTemplate exercises:[TemplateExercise]",
        "TrainingTemplate" to "id:StableUUID name:NormalizedName trainingFocus:[BodyPart] createdAtUTC:Date updatedAtUTC:Date",
        "TemplateExercise" to "id:StableUUID templateID:StableUUID sectionID:StableUUID? orderIndex:UInt32 sourceKind:ExerciseSourceKind sourceID:StableExerciseID? displayNameSnapshot:NormalizedName recordModeSnapshot:RecordMode plannedSets:[TemplatePlannedSet]",
        "TemplatePlannedSet" to "recordMode:RecordMode weightValue:DecimalValue? repetitionCount:DecimalValue? durationSeconds:DecimalValue? unit:MeasurementUnit side:SetSide leftValue:DecimalValue? rightValue:DecimalValue? distanceValue:DecimalValue? speedValue:DecimalValue? resistanceValue:DecimalValue?",
        "SessionSection" to "id:StableUUID ownerKind:SessionSectionOwnerKind ownerID:StableUUID name:NormalizedName orderIndex:UInt32",
        "BodyMetricDefinition" to "id:StableUUID studentID:StableUUID? kind:BodyMetricKind name:NormalizedName unitRuleKind:BodyMetricUnitRuleKind currentUnit:String lifecycle:BodyMetricLifecycle createdAtUTC:Date updatedAtUTC:Date",
        "BodyMeasurement" to "id:StableUUID studentID:StableUUID metricID:StableUUID localCalendarDay:LocalDate value:DecimalValue enteredUnit:String createdAtUTC:Date updatedAtUTC:Date",
        "LocalDate" to "year:Int month:Int day:Int",
        "LocalTime" to "hour:Int minute:Int",
    )
    private val enums = mapOf(
        "StudentSex" to "male female other undisclosed",
        "StudentLifecycle" to "active archived",
        "ExerciseKind" to "builtIn custom",
        "ExerciseLifecycle" to "active archived",
        "ExerciseClaimScope" to "activeCatalog currentSession",
        "ExerciseSourceKind" to "builtIn custom sessionOnly",
        "SessionState" to "inProgress completed abandonedEmpty",
        "SetRecordingState" to "draft pending completed",
        "MeasurementUnit" to "kilograms pounds repetitions seconds none",
        "RecordMode" to "weightReps reps duration cardio",
        "SetSide" to "none left right bilateral",
        "AppointmentStatus" to "scheduled inProgress completed cancelled absent",
        "AbsentCreditChoice" to "charged notCharged",
        "ReminderLeadMinutes" to "15 30 60 120",
        "RecurrenceSeriesStatus" to "active ended",
        "RecurrenceInterval" to "2 3 7",
        "CoursePackageStatus" to "active ended",
        "CreditDirection" to "debit credit",
        "CreditReasonKind" to "sessionComplete appointmentAbsent adhocSession manualCorrection sessionReopen",
        "SessionSectionOwnerKind" to "session template",
        "BodyMetricKind" to "builtIn custom",
        "BodyMetricUnitRuleKind" to "weight length percent customUnit",
        "BodyMetricLifecycle" to "active archived",
        "BodyPart" to "chest shoulders back thighs calves arms glutes core",
        "ShareReportFreshness" to "current stale",
    )
    fun validate(section: Int, value: JsonObject) { validateValue(sections[section], value) }
    private fun invalid(): Nothing = throw FcbkException(FcbkError.INVALID_STATE)
    private fun validateValue(type: String, value: JsonValue?) {
        if (type.endsWith('?')) {
            if (value == null || value == JsonNull) return
            validateValue(type.dropLast(1), value); return
        }
        if (value == null || value == JsonNull) invalid()
        if (type.startsWith('[')) {
            val array = value as? JsonArray ?: invalid()
            array.elements.forEach { validateValue(type.substring(1, type.length - 1), it) }; return
        }
        enums[type]?.let { choices ->
            val raw = if (type == "ReminderLeadMinutes" || type == "RecurrenceInterval") {
                (value as? JsonNumber)?.toLongOrNull()?.toString() ?: invalid()
            } else (value as? JsonString)?.value ?: invalid()
            if (raw !in choices.split(' ')) invalid()
            return
        }
        when (type) {
            "Bool" -> if (value !is JsonBool) invalid()
            "String" -> if (value !is JsonString) invalid()
            "Int", "Int64" -> if ((value as? JsonNumber)?.toLongOrNull() == null) invalid()
            "UInt16", "UInt32", "UInt64" -> {
                val n = (value as? JsonNumber)?.toULongOrNull() ?: invalid()
                if (type == "UInt16" && n > 65535uL || type == "UInt32" && n > 4294967295uL) invalid()
            }
            "StableUUID" -> CanonicalJsonWire.decodeFcbkUuid(value)
            "Date" -> CanonicalJsonWire.decodeFcbkInstant(value)
            "DecimalValue" -> CanonicalJsonWire.decodeDecimal(value)
            "StableExerciseID", "NormalizedName", "ValidatedText" -> {
                val text = (value as? JsonString)?.value ?: invalid()
                val canonical = Normalizer.normalize(text.trim { it.isWhitespace() || Character.isSpaceChar(it) }, Normalizer.Form.NFC)
                if (canonical.isEmpty() || canonical.toByteArray(Charsets.UTF_8).size > 65536) invalid()
            }
            "RecurrenceTermination" -> {
                val obj = value as? JsonObject ?: invalid()
                val known = obj.keys.intersect(setOf("endDate", "repeatCount"))
                if (known.size != 1) invalid()
                val tag = known.single()
                val associated = (obj[tag] as? JsonObject)?.get("_0") ?: invalid()
                validateValue(if (tag == "endDate") "LocalDate" else "Int", associated)
            }
            else -> {
                val obj = value as? JsonObject ?: invalid()
                val rule = fields[type] ?: error("Unregistered wire type")
                rule.split(' ').forEach { token ->
                    val (key, fieldType) = token.split(':')
                    validateValue(fieldType, obj[key])
                }
                if (type == "ExerciseCatalogItem") {
                    val kind = (obj["kind"] as JsonString).value
                    if ((kind == "builtIn") != (obj.optionalString("provenanceRef") != null)) invalid()
                }
            }
        }
    }
}
