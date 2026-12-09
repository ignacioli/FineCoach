package com.ignacioli.finecoach.designsystem

import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.ExerciseCatalogLoader
import com.ignacioli.finecoach.core.application.ExerciseCatalogMetadata
import com.ignacioli.finecoach.core.domain.common.BodyPart
import com.ignacioli.finecoach.core.domain.common.EquipmentClass
import com.ignacioli.finecoach.core.domain.common.StableExerciseID
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Product-owned §7.1 artwork. No fallback for custom/unmapped equipment. */
enum class FcEquipmentIcon(val drawable: Int) {
    barbell(R.drawable.ic_equipment_barbell),
    bike(R.drawable.ic_equipment_bike),
    bodyweight(R.drawable.ic_equipment_bodyweight),
    cable_crossover(R.drawable.ic_equipment_cable_crossover),
    cable_machine(R.drawable.ic_equipment_cable_machine),
    dumbbell(R.drawable.ic_equipment_dumbbell),
    hack_squat(R.drawable.ic_equipment_hack_squat),
    hip_adduction(R.drawable.ic_equipment_hip_adduction),
    jump_rope(R.drawable.ic_equipment_jump_rope),
    kettlebell(R.drawable.ic_equipment_kettlebell),
    leg_extension(R.drawable.ic_equipment_leg_extension),
    pec_deck(R.drawable.ic_equipment_pec_deck),
    plate_loaded(R.drawable.ic_equipment_plate_loaded),
    pull_up_bar(R.drawable.ic_equipment_pull_up_bar),
    resistance_band(R.drawable.ic_equipment_resistance_band),
    rowing_machine(R.drawable.ic_equipment_rowing_machine),
    shoulder_press(R.drawable.ic_equipment_shoulder_press),
    smith_machine(R.drawable.ic_equipment_smith_machine),
    suspension_trainer(R.drawable.ic_equipment_suspension_trainer),
    tbar_row(R.drawable.ic_equipment_tbar_row),
    treadmill(R.drawable.ic_equipment_treadmill);
    companion object {
        fun iconForKeys(equipmentClass: EquipmentClass?, primaryMuscleGroup: BodyPart?): FcEquipmentIcon? =
            when (equipmentClass) {
                EquipmentClass.barbell -> barbell
                EquipmentClass.dumbbell -> dumbbell
                EquipmentClass.bodyweight -> bodyweight
                EquipmentClass.cable -> cable_crossover
                EquipmentClass.smithMachine -> smith_machine
                EquipmentClass.kettlebell -> kettlebell
                EquipmentClass.hackSquat -> hack_squat
                EquipmentClass.plateLoaded -> plate_loaded
                EquipmentClass.suspension -> suspension_trainer
                EquipmentClass.pullUpBar -> pull_up_bar
                EquipmentClass.resistanceBand -> resistance_band
                EquipmentClass.machine -> when (primaryMuscleGroup) {
                    BodyPart.chest -> pec_deck
                    BodyPart.shoulders -> shoulder_press
                    BodyPart.thighs -> leg_extension
                    BodyPart.glutes -> hip_adduction
                    BodyPart.calves -> hack_squat
                    BodyPart.back -> tbar_row
                    BodyPart.arms, BodyPart.core, null -> null
                }
                EquipmentClass.other, null -> null
            }

        fun icon(equipmentClass: String?, primaryMuscleGroup: String?): FcEquipmentIcon? =
            iconForKeys(EquipmentClass.fromLabel(equipmentClass), BodyPart.fromLabel(primaryMuscleGroup))
    }
}

@Composable
fun FcEquipmentIconView(icon: FcEquipmentIcon, modifier: Modifier = Modifier) {
    Icon(painterResource(icon.drawable), contentDescription = null,
        modifier = modifier.size(FcComponentMetrics.icon), tint = FcColors.actionPrimary)
}

/** Read the approved catalog facets only; never infer equipment from a display name. */
@Composable
fun FcEquipmentIconForExercise(id: StableExerciseID?, modifier: Modifier = Modifier) {
    if (id == null) return
    val metadata = rememberExerciseCatalogMetadata()
    val facet = metadata[id] ?: return
    FcEquipmentIcon.icon(facet.equipmentClass, facet.primaryMuscleGroup)?.let { FcEquipmentIconView(it, modifier) }
}

/** Composition only reads cached facets; a cold cache is filled off the main thread. */
@Composable
internal fun rememberExerciseCatalogMetadata(): Map<StableExerciseID, ExerciseCatalogMetadata> {
    val assets = LocalContext.current.applicationContext.assets
    val loader = remember(assets) { ExerciseCatalogLoader(assets) }
    val metadata by produceState(loader.cachedMetadata(), assets) {
        if (value.isEmpty()) {
            value = withContext(Dispatchers.IO) {
                try { loader.load(Instant.EPOCH).metadata }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { loader.cachedMetadata() }
            }
        }
    }
    return metadata
}
