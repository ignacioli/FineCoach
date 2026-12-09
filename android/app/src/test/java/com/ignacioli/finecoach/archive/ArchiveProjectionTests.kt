// fictional-data: all names, identities, measurements and training records are synthetic.
package com.ignacioli.finecoach.archive

import com.ignacioli.finecoach.core.archive.*
import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import java.io.File
import java.nio.ByteBuffer

class ArchiveProjectionTests {
    private val now=Instant.parse("2026-10-09T08:00:00Z")
    private val identity=ArchiveIdentity(UUID(0,100),UUID(0,101))
    private val source=ArchiveSource(ArchiveStudent("虚构学员","male"),listOf(ArchiveSession(now,"2026-10-09",60,listOf("chest"),"虚构总结",
        listOf(ArchiveSection("虚构分区",listOf(ArchiveExercise("synthetic","builtIn",false,"虚构动作",ArchiveCatalog(listOf("胸"),emptyList(),"杠铃","虚构来源","虚构许可","虚构许可正文"),"weightReps",listOf(ArchiveSet("kilograms","none","12.5","8")))))))),
        listOf(ArchiveMetric("synthetic-metric","custom","虚构指标","cm",listOf(ArchiveMeasurement("2026-10-09","34.5","cm")))))
    @Test fun projectionHasOnlyAllowlistedFieldsAndNoExcludedSourceColumns() {
        val fields=mapOf(ArchiveStudent::class.java to setOf("displayName","sex"),ArchiveSource::class.java to setOf("student","sessions","bodyMetrics"),
            ArchiveSession::class.java to setOf("completedAtUTC","localDate","durationMinutes","trainingFocus","summary","sections"),
            ArchiveExercise::class.java to setOf("identity","kind","isAssisted","name","catalog","recordMode","sets"),
            ArchiveCatalog::class.java to setOf("primaryMuscles","secondaryMuscles","equipment","sourceName","licenseName","licenseText"),
            ArchiveSet::class.java to setOf("unit","side","weightValue","repetitionCount","durationSeconds","leftValue","rightValue","distanceValue","speedValue","resistanceValue"),
            ArchiveSection::class.java to setOf("name","exercises"),ArchiveMetric::class.java to setOf("identity","kind","name","unit","measurements"),
            ArchiveMeasurement::class.java to setOf("localDay","value","enteredUnit"),ArchiveIdentity::class.java to setOf("sourceID","studentArchiveID"))
        fields.forEach { (type,allowed) -> assertTrue(type.declaredFields.filterNot { it.isSynthetic || java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }.toSet() == allowed) }
        val root=File(System.getProperty("finecoach.storageProjectDirectory"),"src/main/java/com/ignacioli/finecoach/core/archive")
        val sourceText=root.listFiles()!!.joinToString("\n") { it.readText() }
        listOf("injuryNotes","privateCoachNote","actionPrivateNote","course_packages","appointments","credit_adjustments","phone","wechatID","trainingGoal","training_templates","images").forEach { assertFalse(sourceText.contains(it)) }
    }
    @Test fun eachModuleControlsItsProjectedContentAndDependencies() {
        for(module in ArchiveModule.entries) {
            val selection=ArchiveSelection(ArchiveModule.entries.toSet()-module)
            val frames=ArchiveProjection.frames(source,selection,identity,now)
            val flags=frames.first().value(CanonicalJsonProfile.FCPA).requireObject("modules")
            assertTrue(flags[module.name] == JsonBool(false))
            if(module == ArchiveModule.trainingRecords) assertTrue(frames.none { it.section in 3..4 || it.section == 8 })
            if(module == ArchiveModule.summaries) assertTrue(frames.none { it.section == 5 })
            if(module == ArchiveModule.bodyData) assertTrue(frames.none { it.section in 6..7 })
            if(module == ArchiveModule.exerciseInfo) assertTrue(frames.filter { it.section == 3 }.all { it.value(CanonicalJsonProfile.FCPA)["name"] == null })
        }
        val summaries=ArchiveProjection.frames(source,ArchiveSelection(setOf(ArchiveModule.summaries)),identity,now)
        assertTrue(summaries.single { it.section==5 }.value(CanonicalJsonProfile.FCPA)["sessionKey"] == null)
        assertTrue(ArchiveProjection.frames(source,ArchiveSelection(metrics=emptySet()),identity,now).none { it.section in 6..7 })
    }
    @Test fun encodedBytesReadBackThroughT013AndUseFrozenKdf() {
        val frames=ArchiveProjection.frames(source,ArchiveSelection(),identity,now)
        val bytes=FcpaCodec.encode(frames,"synthetic-passphrase")
        assertEquals(600000,ByteBuffer.wrap(bytes).getInt(12))
        assertTrue(FcpaCodec.plaintext(frames).contentEquals(FcpaCodec.plaintext(FcpaCodec.decode(bytes,"synthetic-passphrase"))))
        val decoded=FcpaCodec.decode(bytes,"synthetic-passphrase").first().value(CanonicalJsonProfile.FCPA)
        assertTrue(decoded["sourceID"] == JsonString(identity.sourceID.toString().uppercase()))
        assertEquals("FineCoach-档案-20261009-1600.fcarchive",ArchiveProjection.fileName(now,ZoneId.of("Asia/Shanghai"),java.util.Locale.SIMPLIFIED_CHINESE))
        assertEquals("FineCoach-Archive-20261009-1600.fcarchive",ArchiveProjection.fileName(now,ZoneId.of("Asia/Shanghai"),java.util.Locale.US))
    }    @Test fun projectedAllSectionsHaveTheIosGoldenWireStructure() {
        val entry=com.ignacioli.finecoach.interop.GoldenSupport.entries("fcpa").first()
        val golden=com.ignacioli.finecoach.interop.GoldenSupport.expected(entry)
        val actual=ArchiveProjection.frames(source,ArchiveSelection(),identity,now)
        fun shape(v:JsonValue):Set<String> = when(v) {
            is JsonObject -> v.entries.flatMap { (key,value) -> listOf(key)+shape(value).map { "$key.$it" } }.toSet()
            is JsonArray -> v.elements.flatMap { shape(it) }.toSet()
            else -> emptySet()
        }
        assertTrue(actual.map { it.section } == golden.map { it.section })
        actual.zip(golden).forEach { (a,g) -> assertTrue(shape(a.value(CanonicalJsonProfile.FCPA)) == shape(g.value(CanonicalJsonProfile.FCPA))) }
    }
    private fun decodedSourceName(input:ArchiveSource):String {
        val frames=ArchiveProjection.frames(input,ArchiveSelection(),identity,now)
        val decoded=FcpaCodec.decode(FcpaCodec.encode(frames,"fictional-passphrase"),"fictional-passphrase")
        return (decoded.single { it.section==8 }.value(CanonicalJsonProfile.FCPA)["sourceName"] as JsonString).value
    }
    private fun withCatalogSources(names:List<String>):ArchiveSource {
        val session=source.sessions.single()
        val group=session.sections.single()
        val exercise=group.exercises.single()
        return source.copy(sessions=listOf(session.copy(sections=listOf(group.copy(exercises=names.mapIndexed { index,name ->
            exercise.copy(identity="fictional-source-$index",catalog=exercise.catalog!!.copy(sourceName=name))
        })))))
    }
    @Test fun attributionWireDeduplicatesSortsAndUsesCommaSpace() {
        val names=listOf("zeta:fictional", "wger.de:fictional-a", "alpha:fictional", "wger.de:fictional-b")
            .map { archiveSourceName(it,"fictional-owner") }
        assertEquals("alpha, wger.de, zeta",decodedSourceName(withCatalogSources(names)))
        assertEquals("fictional-owner",decodedSourceName(withCatalogSources(listOf(archiveSourceName(":","fictional-owner")))))
        assertEquals("prefix",decodedSourceName(withCatalogSources(listOf(archiveSourceName("::prefix:fictional","fictional-owner")))))
    }
    @Test fun attributionWireValueMatchesReadOnlyIosGolden() {
        val support=com.ignacioli.finecoach.interop.GoldenSupport
        val entry=support.entries("fcpa").first { it.containsKey("expectedPath") }
        val golden=support.expected(entry).single { it.section==8 }.value(CanonicalJsonProfile.FCPA)
        val expected=(golden["sourceName"] as JsonString).value
        assertEquals(expected,decodedSourceName(withCatalogSources(listOf(archiveSourceName(expected,"fictional-owner")))))
    }

}
