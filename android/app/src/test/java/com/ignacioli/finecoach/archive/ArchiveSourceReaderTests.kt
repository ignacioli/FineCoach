// fictional-data: synthetic Room records and public catalog provenance only.
package com.ignacioli.finecoach.archive

import com.ignacioli.finecoach.core.archive.*
import com.ignacioli.finecoach.core.application.ExerciseCatalogLoader
import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.storage.FineCoachDatabaseFactory
import com.ignacioli.finecoach.storage.backup.BackupInventoryMapper
import com.ignacioli.finecoach.backup.backupTest
import com.ignacioli.finecoach.backup.goldenFrames
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36])
class ArchiveSourceReaderTests {
    @Test fun readerKeepsCompletedSetsAndReusesDurableIdentityWithoutExportingBusinessIds() = backupTest { context ->
        context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        val db=FineCoachDatabaseFactory.create(context)
        try {
            BackupInventoryMapper.write(db,BackupInventoryMapper.prepare(goldenFrames()))
            val id=db.t006aStudentDao().list(true).single().id.toString()
            val reader=ArchiveSourceReader(db,ExerciseCatalogLoader(context.assets).load(Instant.now()),ZoneId.of("Asia/Shanghai"))
            val source=reader.read(id)
            assertEquals(1,source.sessions.size)
            assertTrue(source.sessions.flatMap { it.sections }.flatMap { it.exercises }.flatMap { it.sets }.isNotEmpty())
            assertEquals(1,source.bodyMetrics.size)
            val identity=reader.identity(id)
            assertTrue(identity==reader.identity(id))
            val frames=ArchiveProjection.frames(source,ArchiveSelection(),identity,Instant.parse("2026-10-10T00:00:00Z"))
            assertTrue(frames.none { it.jsonUTF8.toString(Charsets.UTF_8).contains(id,ignoreCase=true) })
            db.openHelper.writableDatabase.execSQL("UPDATE training_sets SET state = 'pending'")
            assertTrue(reader.read(id).sessions.flatMap { it.sections }.flatMap { it.exercises }.isEmpty())
            db.openHelper.writableDatabase.execSQL("UPDATE sessions SET state = 'inProgress'")
            assertTrue(reader.read(id).sessions.isEmpty())
        } finally { db.close(); context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME) }
    }    @Test fun builtInAttributionWireUsesIosSourcePrefixAndFallback() = backupTest { context ->
        context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        val db=FineCoachDatabaseFactory.create(context)
        try {
            BackupInventoryMapper.write(db,BackupInventoryMapper.prepare(goldenFrames()))
            val id=db.t006aStudentDao().list(true).single().id.toString()
            val catalog=ExerciseCatalogLoader(context.assets).load(Instant.now())
            val exercise=catalog.records.first { row -> row.provenanceRef?.let { catalog.provenance[it]?.sourceIdentifier?.startsWith("wger.de:") } == true }
            val reference=checkNotNull(exercise.provenanceRef)
            db.openHelper.writableDatabase.execSQL("UPDATE session_exercises SET sourceKind = 'builtIn', sourceID = ?",arrayOf(exercise.exerciseID.value))
            fun wireSourceName(input:com.ignacioli.finecoach.core.application.LoadedExerciseCatalog):String {
                val reader=ArchiveSourceReader(db,input,ZoneId.of("Asia/Shanghai"))
                val frames=ArchiveProjection.frames(reader.read(id),ArchiveSelection(),reader.identity(id),Instant.parse("2026-10-10T00:00:00Z"))
                val codec=com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec
                val decoded=codec.decode(codec.encode(frames,"fictional-passphrase"),"fictional-passphrase")
                return (decoded.single { it.section==8 }.value(CanonicalJsonProfile.FCPA)["sourceName"] as JsonString).value
            }
            assertEquals("wger.de",wireSourceName(catalog))
            val facts=catalog.provenance.getValue(reference)
            val missing=catalog.copy(provenance=catalog.provenance+(reference to facts.copy(sourceIdentifier="",authorOrOwner="fictional-owner")))
            assertEquals("fictional-owner",wireSourceName(missing))
            val noColon=catalog.copy(provenance=catalog.provenance+(reference to facts.copy(sourceIdentifier="fictional-source",authorOrOwner="fictional-owner")))
            assertEquals("fictional-source",wireSourceName(noColon))
        } finally { db.close(); context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME) }
    }

}
