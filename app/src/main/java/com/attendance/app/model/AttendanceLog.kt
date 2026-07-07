package com.attendance.app.model

import com.google.firebase.firestore.PropertyName
import java.util.UUID

/**
 * Record absensi tersimpan di Firestore → collection: "attendance"
 */
data class AttendanceLog(
    val id: String = UUID.randomUUID().toString(),
    @get:PropertyName("userId")
    val userId: String = "",
    @get:PropertyName("userName")
    val userName: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    @get:PropertyName("type")
    val type: PunchType = PunchType.PUNCH_IN,
    @get:PropertyName("userLat")
    val userLat: Double = 0.0,
    @get:PropertyName("userLng")
    val userLng: Double = 0.0,
    @get:PropertyName("distanceFromOffice")
    val distanceFromOffice: Float = 0.0f,
    @get:PropertyName("securityStatus")
    val securityStatus: SecurityStatus = SecurityStatus.VERIFIED_SECURE
) {
    fun toFirestoreMap(): Map<String, Any> {
        return mapOf(
            "id" to id,
            "userId" to userId,
            "userName" to userName,
            "timestamp" to timestamp,
            "type" to type.firestoreValue,
            "userLat" to userLat,
            "userLng" to userLng,
            "distanceFromOffice" to distanceFromOffice,
            "securityStatus" to securityStatus.firestoreValue
        )
    }

    companion object {
        fun fromFirestoreMap(data: Map<String, Any?>): AttendanceLog {
            return AttendanceLog(
                id = data["id"] as? String ?: UUID.randomUUID().toString(),
                userId = data["userId"] as? String ?: "",
                userName = data["userName"] as? String ?: "",
                timestamp = data["timestamp"] as? Long ?: System.currentTimeMillis(),
                type = PunchType.fromString(data["type"] as? String ?: "PUNCH_IN"),
                userLat = (data["userLat"] as? Number)?.toDouble() ?: 0.0,
                userLng = (data["userLng"] as? Number)?.toDouble() ?: 0.0,
                distanceFromOffice = (data["distanceFromOffice"] as? Number)?.toFloat() ?: 0.0f,
                securityStatus = SecurityStatus.fromString(
                    data["securityStatus"] as? String ?: "VERIFIED_SECURE"
                )
            )
        }
    }
}
