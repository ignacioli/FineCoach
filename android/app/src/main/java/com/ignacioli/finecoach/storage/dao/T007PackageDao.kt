package com.ignacioli.finecoach.storage.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Update
import com.ignacioli.finecoach.storage.entity.CoursePackageEntity
import com.ignacioli.finecoach.storage.entity.CreditAdjustmentEntity
import java.util.UUID

@Dao
interface T007PackageDao {
    @Query("SELECT * FROM active_package_claims WHERE studentID IN (:ids)")
    fun activeClaims(ids: List<UUID>): List<PackageClaimListRow>

    @Query("SELECT * FROM course_packages WHERE studentID IN (:ids)")
    fun packages(ids: List<UUID>): List<PackageListRow>

    @Query("SELECT ca.* FROM credit_adjustments ca INNER JOIN course_packages cp ON cp.id = ca.packageID WHERE cp.studentID IN (:ids)")
    fun adjustments(ids: List<UUID>): List<AdjustmentListRow>
    @Update
    fun updateCoursePackage(row: CoursePackageEntity): Int

    @Query("DELETE FROM active_package_claims WHERE studentID = :studentID")
    fun deleteActivePackageClaim(studentID: UUID): Int

    @Query("SELECT * FROM course_packages WHERE studentID = :studentID")
    fun listCoursePackages(studentID: UUID): List<CoursePackageEntity>

    @Query("SELECT * FROM credit_adjustments WHERE packageID = :packageID")
    fun listCreditAdjustments(packageID: UUID): List<CreditAdjustmentEntity>

    @Query("SELECT * FROM credit_adjustments WHERE sourceEventKey = :sourceEventKey LIMIT 1")
    fun findCreditAdjustmentBySourceEventKey(sourceEventKey: String): CreditAdjustmentEntity?

    @Query(
        """
        SELECT ca.* FROM credit_adjustments AS ca
        INNER JOIN course_packages AS cp ON cp.id = ca.packageID
        WHERE cp.studentID = :studentID
        """,
    )
    fun listStudentCreditAdjustments(studentID: UUID): List<CreditAdjustmentEntity>
}

// Read projections have no entity validators; one invalid row must not abort materialization.
data class PackageClaimListRow(val studentID: String, val packageID: String)
data class PackageListRow(val id: String, val studentID: String, val name: String?, val totalCredits: Long,
    val remainingCreditsCache: Long, val startDate: String?, val endDate: String?, val status: String,
    val createdAtUTC: String, val updatedAtUTC: String)
data class AdjustmentListRow(val id: String, val packageID: String, val direction: String, val amount: Long,
    val reasonKind: String, val reasonText: String?, val linkedSessionID: String?, val linkedAppointmentID: String?,
    val sourceEventKey: String, val createdAtUTC: String)
