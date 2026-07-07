package com.attendance.app.model

import com.google.firebase.firestore.PropertyName

/**
 * Kantor geofence dikelola oleh Super Admin.
 * Tersimpan di Firestore → collection: "geofence" → document: "active"
 */
data class OfficeGeofence(
    val id: String = "active",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    @get:PropertyName("radiusInMeters")
    val radiusInMeters: Float = 50.0f,
    @get:PropertyName("locationName")
    val locationName: String = "Office",
    @get:PropertyName("updatedBy")
    val updatedBy: String = "",
    @get:PropertyName("updatedAt")
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toFirestoreMap(): Map<String, Any> {
        return mapOf(
            "id" to id,
            "latitude" to latitude,
            "longitude" to longitude,
            "radiusInMeters" to radiusInMeters,
            "locationName" to locationName,
            "updatedBy" to updatedBy,
            "updatedAt" to updatedAt
        )
    }

    companion object {
        fun fromFirestoreMap(data: Map<String, Any?>): OfficeGeofence {
            return OfficeGeofence(
                id = data["id"] as? String ?: "active",
                latitude = (data["latitude"] as? Number)?.toDouble() ?: 0.0,
                longitude = (data["longitude"] as? Number)?.toDouble() ?: 0.0,
                radiusInMeters = (data["radiusInMeters"] as? Number)?.toFloat() ?: 50.0f,
                locationName = data["locationName"] as? String ?: "Office",
                updatedBy = data["updatedBy"] as? String ?: "",
                updatedAt = data["updatedAt"] as? Long ?: System.currentTimeMillis()
            )
        }
    }
}
