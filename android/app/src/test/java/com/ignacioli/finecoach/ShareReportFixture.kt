// fictional-data: 王小明, fixed 2025 training history and every numeric value are invented design examples.
package com.ignacioli.finecoach

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.domain.training.*
import com.ignacioli.finecoach.core.domain.progress.SessionGains
import com.ignacioli.finecoach.core.reporting.*
import com.ignacioli.finecoach.features.share.*
import java.time.*
import java.util.UUID

internal class ShareReportFixture {
    val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    val at: Instant = Instant.parse("2025-09-25T03:00:00Z")
    private fun uuid(key: String) = UUID.nameUUIDFromBytes(key.toByteArray()).toString()
    private val student = StudentID.parse(uuid("student"))
    private val catalog = ExerciseCatalogLoader(ApplicationProvider.getApplicationContext<Context>().assets).load(at)
    private val names = listOf("杠铃深蹲","腿屈伸","髋外展","哑铃箭步蹲")
    private val sources = names.map { name -> catalog.records.single { it.canonicalName == (if (name == "髋外展") "器械髋外展" else name) }.exerciseID }
    private val weights = listOf(listOf("60" to "12","80" to "10","90" to "8","90" to "8"),listOf("35" to "15","40" to "12","40" to "12"),listOf("45" to "15","50" to "15","50" to "12"),listOf("12" to "10","12" to "10"))
    private fun session(number: Int, date: Instant, current: Boolean): CompletedSession {
        val sid = SessionID.parse(uuid("session-$number"))
        val exercises = names.mapIndexed { i,name ->
            val eid = SessionExerciseID.parse(uuid("exercise-$number-$i"))
            val values = if (current) weights[i] else when(i) { 0 -> listOf("90" to "6"); 1 -> listOf("35" to "15"); else -> weights[i] }
            val sets = values.mapIndexed { n,(weight,reps) -> TrainingSet.makeDraft(TrainingSetID.parse(uuid("set-$number-$i-$n")),eid,n.toUInt(),
                TrainingSetInput(RecordMode.weightReps,weightValue=weight,repetitionCount=reps,unit=MeasurementUnit.kilograms),date).confirmed(date) }
            SessionExercise(eid,sid,i.toUInt(),ExerciseSourceKind.builtIn,sources[i],NormalizedName.parse(name),RecordMode.weightReps,null,sets=sets)
        }
        return CompletedSession(sid,student,NormalizedName.parse("王小明"),date.minusSeconds(3480),date,setOf(BodyPart.thighs,BodyPart.glutes),
            SessionNotes(null,null,emptyMap()),exercises,SessionStatistics(exercises.sumOf { it.sets.size },DecimalValue.parse("3480"),
                exercises.flatMap { it.sets }.mapNotNull { it.ordinaryVolumeContribution() }.fold(DecimalValue.ZERO) { a,b -> a.adding(b) }),1uL)
    }
    val completed = session(25,at,true)
    val history = (0 until 24).map { i ->
        val day = when { i < 9 -> at.minusSeconds((70L+i)*86400); i == 23 -> at.minusSeconds(86400); else -> at.minusSeconds(((i-9)/2*7L+7+(i%2))*86400) }
        session(i,day,false)
    }
    val gains = SessionGains.evaluate(completed,history,zone)
    fun state() = ShareReportState(completed,gains,catalog.metadata)
    fun dto() = ShareReportPolicy.makeDTO(completed,ShareReportSelection(gains=true),gains,catalog.metadata)
}
