package com.attendance.app.model

import com.google.firebase.firestore.PropertyName

// ─── Enums ───────────────────────────────────────────────

enum class UserRole(val firestoreValue: String) {
    @PropertyName("SUPER_ADMIN")
    SUPER_ADMIN("SUPER_ADMIN"),

    @PropertyName("EMPLOYEE")
    EMPLOYEE("EMPLOYEE");

    companion object {
        fun fromString(value: String): UserRole {
            return entries.firstOrNull { it.firestoreValue == value } ?: EMPLOYEE
        }
    }
}

enum class PunchType(val firestoreValue: String) {
    @PropertyName("PUNCH_IN")
    PUNCH_IN("PUNCH_IN"),

    @PropertyName("PUNCH_OUT")
    PUNCH_OUT("PUNCH_OUT");

    companion object {
        fun fromString(value: String): PunchType {
            return entries.firstOrNull { it.firestoreValue == value } ?: PUNCH_IN
        }
    }
}

enum class SecurityStatus(val firestoreValue: String) {
    @PropertyName("VERIFIED_SECURE")
    VERIFIED_SECURE("VERIFIED_SECURE"),

    @PropertyName("REJECTED_MOCK_GPS")
    REJECTED_MOCK_GPS("REJECTED_MOCK_GPS"),

    @PropertyName("REJECTED_ROOTED")
    REJECTED_ROOTED("REJECTED_ROOTED"),

    @PropertyName("REJECTED_OUT_OF_BOUNDS")
    REJECTED_OUT_OF_BOUNDS("REJECTED_OUT_OF_BOUNDS");

    companion object {
        fun fromString(value: String): SecurityStatus {
            return entries.firstOrNull { it.firestoreValue == value } ?: REJECTED_OUT_OF_BOUNDS
        }
    }
}

// ─── User Data Class ─────────────────────────────────────

data class User(
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    @get:PropertyName("role")
    val role: UserRole = UserRole.EMPLOYEE,
    @get:PropertyName("isActive")
    val isActive: Boolean = true
) {
    /** Konversi ke Map untuk Firestore */
    fun toFirestoreMap(): Map<String, Any> {
        return mapOf(
            "uid" to uid,
            "name" to name,
            "email" to email,
            "role" to role.firestoreValue,
            "isActive" to isActive
        )
    }

    companion object {
        fun fromFirestoreMap(data: Map<String, Any?>): User {
            return User(
                uid = data["uid"] as? String ?: "",
                name = data["name"] as? String ?: "",
                email = data["email"] as? String ?: "",
                role = UserRole.fromString(data["role"] as? String ?: "EMPLOYEE"),
                isActive = data["isActive"] as? Boolean ?: true
            )
        }
    }
}
