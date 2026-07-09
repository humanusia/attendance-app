package com.attendance.app.repository

import com.attendance.app.model.AttendanceLog
import com.attendance.app.model.OfficeGeofence
import com.attendance.app.model.User
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Calendar

/**
 * Single source of truth untuk Firebase Auth + Firestore.
 * Semua operasi mengembalikan Result<T> agar error handling konsisten.
 */
class FirestoreRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    companion object {
        const val USERS_COLLECTION = "users"
        const val GEOFENCE_COLLECTION = "geofence"
        const val GEOFENCE_DOC = "active"
        const val ATTENDANCE_COLLECTION = "attendance"
    }

    // ─── AUTH ─────────────────────────────────────────────

    suspend fun login(email: String, password: String): Result<User> {
        return try {
            val authResult = auth.signInWithEmailAndPassword(email, password).await()
            val uid = authResult.user?.uid ?: return Result.failure(
                Exception("Login failed: no UID returned")
            )
            fetchUser(uid)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun register(email: String, password: String, name: String): Result<User> {
        return try {
            val authResult = auth.createUserWithEmailAndPassword(email, password).await()
            val uid = authResult.user?.uid ?: return Result.failure(
                Exception("Registration failed: no UID returned")
            )

            val user = User(
                uid = uid,
                name = name,
                email = email,
                role = com.attendance.app.model.UserRole.EMPLOYEE,
                isActive = true
            )

            firestore.collection(USERS_COLLECTION)
                .document(uid)
                .set(user.toFirestoreMap())
                .await()

            Result.success(user)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun logout() {
        auth.signOut()
    }

    fun getCurrentUserId(): String? {
        return auth.currentUser?.uid
    }

    // ─── USER ─────────────────────────────────────────────

    suspend fun fetchUser(uid: String): Result<User> {
        return try {
            val doc = firestore.collection(USERS_COLLECTION)
                .document(uid)
                .get()
                .await()

            val data = doc.data
                ?: return Result.failure(Exception("User document not found for uid=$uid"))
            Result.success(User.fromFirestoreMap(data))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Flow: real-time listener untuk dokumen user.
     */
    fun observeUser(uid: String): Flow<User> = callbackFlow {
        val listener = firestore.collection(USERS_COLLECTION)
            .document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    // Log error, jangan close — network transient bisa recover
                    android.util.Log.e("FirestoreRepo", "observeUser error", error)
                    return@addSnapshotListener
                }
                val data = snapshot?.data
                if (data != null) {
                    trySend(User.fromFirestoreMap(data))
                }
                }
            }

        awaitClose { listener.remove() }
    }

    // ─── GEOFENCE ─────────────────────────────────────────

    suspend fun updateGeofence(geofence: OfficeGeofence): Result<Unit> {
        return try {
            firestore.collection(GEOFENCE_COLLECTION)
                .document(GEOFENCE_DOC)
                .set(geofence.toFirestoreMap())
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Flow real-time: tiap admin update geofence,
     * semua employee device langsung dapat update.
     */
    fun observeGeofence(): Flow<OfficeGeofence> = callbackFlow {
        val listener = firestore.collection(GEOFENCE_COLLECTION)
            .document(GEOFENCE_DOC)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    android.util.Log.e("FirestoreRepo", "observeGeofence error", error)
                    return@addSnapshotListener
                }
                val data = snapshot?.data
                if (data != null) {
                    trySend(OfficeGeofence.fromFirestoreMap(data))
                } else {
                    trySend(OfficeGeofence())
                }
            }

        awaitClose { listener.remove() }
    }

    // ─── ATTENDANCE ───────────────────────────────────────

    suspend fun saveAttendanceLog(log: AttendanceLog): Result<Unit> {
        return try {
            firestore.collection(ATTENDANCE_COLLECTION)
                .document(log.id)
                .set(log.toFirestoreMap())
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Flow: log absensi employee hari ini.
     */
    fun observeTodayAttendance(userId: String): Flow<List<AttendanceLog>> = callbackFlow {
        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val query = firestore.collection(ATTENDANCE_COLLECTION)
            .whereEqualTo("userId", userId)
            .whereGreaterThanOrEqualTo("timestamp", startOfDay)
            .orderBy("timestamp", Query.Direction.DESCENDING)

        val listener = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                android.util.Log.e("FirestoreRepo", "observeTodayAttendance error", error)
                return@addSnapshotListener
            }
            val logs = snapshot?.documents?.mapNotNull { doc ->
                doc.data?.let { AttendanceLog.fromFirestoreMap(it) }
            } ?: emptyList()
            trySend(logs)
        }

        awaitClose { listener.remove() }
    }

    /**
     * Flow: SEMUA log absensi — buat Super Admin monitoring.
     */
    fun observeAllAttendance(): Flow<List<AttendanceLog>> = callbackFlow {
        val query = firestore.collection(ATTENDANCE_COLLECTION)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(100)

        val listener = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                android.util.Log.e("FirestoreRepo", "observeAllAttendance error", error)
                return@addSnapshotListener
            }
            val logs = snapshot?.documents?.mapNotNull { doc ->
                doc.data?.let { AttendanceLog.fromFirestoreMap(it) }
            } ?: emptyList()
            trySend(logs)
        }

        awaitClose { listener.remove() }
    }
}
