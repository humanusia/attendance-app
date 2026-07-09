package com.attendance.app.viewmodel

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.attendance.app.model.AttendanceLog
import com.attendance.app.model.OfficeGeofence
import com.attendance.app.model.PunchType
import com.attendance.app.model.SecurityStatus
import com.attendance.app.repository.FirestoreRepository
import com.attendance.app.repository.LocationRepository
import com.attendance.app.security.SecurityCheckUtil
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// ─── UI State ─────────────────────────────────────────────

data class EmployeeUiState(
    // GPS
    val currentLocation: Location? = null,
    val distanceFromOffice: Float = -1f,

    // Geofence (dari Firestore real-time)
    val geofence: OfficeGeofence = OfficeGeofence(),

    // Security
    val securityStatus: SecurityCheckUtil.SecurityResult = SecurityCheckUtil.SecurityResult(true),
    val isInRange: Boolean = false,
    val canPunch: Boolean = false,

    // Attendance
    val todayLogs: List<AttendanceLog> = emptyList(),
    val lastPunchType: PunchType? = null, // Untuk menentukan PUNCH_IN atau PUNCH_OUT

    // Generic
    val isLoading: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null
)

// ─── ViewModel ────────────────────────────────────────────

class EmployeeViewModel(application: Application) : AndroidViewModel(application) {

    private val locationRepo = LocationRepository(application)
    private val firestoreRepo = FirestoreRepository()

    private val _uiState = MutableStateFlow(EmployeeUiState())
    val uiState: StateFlow<EmployeeUiState> = _uiState.asStateFlow()

    init {
        startMonitoring()
    }

    // ─── MONITORING LOOP ──────────────────────────────────

    private fun startMonitoring() {
        // Combine: lokasi GPS + geofence Firestore → re-evaluasi tiap perubahan
        viewModelScope.launch {
            combine(
                locationRepo.observeLocation(),
                firestoreRepo.observeGeofence()
            ) { location, geofence ->
                evaluateState(location, geofence)
            }.catch { e ->
                _uiState.value = _uiState.value.copy(
                    error = "Monitoring error: ${e.localizedMessage}"
                )
            }.conflate() // Gunakan conflate bukan collectLatest — jangan drop intermediate states
              .collect { state ->
                _uiState.value = state
              }
        }
    }

    /**
     * Core logic: evaluasi keamanan + jarak tiap GPS update.
     */
    private fun evaluateState(
        location: Location,
        geofence: OfficeGeofence
    ): EmployeeUiState {
        val context = getApplication<Application>()

        // 1. Security check
        val securityResult = SecurityCheckUtil.runAllChecks(context, location)

        // 2. Distance calculation
        val distance = locationRepo.calculateDistance(
            location.latitude, location.longitude,
            geofence.latitude, geofence.longitude
        )

        // 3. Status evaluasi
        val isInRange = distance <= geofence.radiusInMeters
        val canPunch = securityResult.isSecure && isInRange

        // 4. Tentukan lastPunchType (untuk toggle PUNCH_IN / PUNCH_OUT)
        val lastPunch = determineLastPunchType(_uiState.value.todayLogs)

        return _uiState.value.copy(
            currentLocation = location,
            distanceFromOffice = distance,
            geofence = geofence,
            securityStatus = securityResult,
            isInRange = isInRange,
            canPunch = canPunch,
            lastPunchType = lastPunch,
            error = null
        )
    }

    // ─── PUNCH ACTION ─────────────────────────────────────

    fun performPunch() {
        val state = _uiState.value
        val userId = firestoreRepo.getCurrentUserId() ?: run {
            _uiState.value = state.copy(error = "Not logged in.")
            return
        }

        val location = state.currentLocation ?: run {
            _uiState.value = state.copy(error = "GPS signal not available.")
            return
        }

        // Re-check security (defense-in-depth)
        val context = getApplication<Application>()
        val securityResult = SecurityCheckUtil.runAllChecks(context, location)

        if (!securityResult.isSecure) {
            _uiState.value = state.copy(
                error = securityResult.failureReason,
                securityStatus = securityResult
            )
            return
        }

        val distance = locationRepo.calculateDistance(
            location.latitude, location.longitude,
            state.geofence.latitude, state.geofence.longitude
        )

        if (distance > state.geofence.radiusInMeters) {
            _uiState.value = state.copy(
                error = "You are ${distance.toInt()}m away. Must be within ${state.geofence.radiusInMeters.toInt()}m."
            )
            return
        }

        val punchType = when (state.lastPunchType) {
            PunchType.PUNCH_IN -> PunchType.PUNCH_OUT
            else -> PunchType.PUNCH_IN
        }

        // ── CRITICAL FIX: Jangan set userName ke UID!
        // Fetch nama dari Firestore dulu, baru create AttendanceLog
        viewModelScope.launch {
            _uiState.value = state.copy(isLoading = true, error = null)

            // Fetch user profile dulu buat dapetin nama
            val user = firestoreRepo.fetchUser(userId).getOrNull()

            val log = AttendanceLog(
                userId = userId,
                userName = user?.name ?: "Employee",
                type = punchType,
                userLat = location.latitude,
                userLng = location.longitude,
                distanceFromOffice = distance,
                securityStatus = SecurityStatus.VERIFIED_SECURE
            )

            firestoreRepo.saveAttendanceLog(log)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        successMessage = "${punchType.firestoreValue} recorded!",
                        lastPunchType = punchType
                    )
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = "Failed to save: ${e.localizedMessage}"
                    )
                }
        }
        }
    }

    // ─── TODAY LOGS ───────────────────────────────────────

    private var logsJob: Job? = null

    fun loadTodayLogs() {
        val userId = firestoreRepo.getCurrentUserId() ?: return

        // Cancel previous listener sebelum bikin baru (cegah leak on rotation)
        logsJob?.cancel()
        logsJob = viewModelScope.launch {
            firestoreRepo.observeTodayAttendance(userId)
                .catch { e ->
                    _uiState.value = _uiState.value.copy(
                        error = "Failed to load logs: ${e.localizedMessage}"
                    )
                }
                .collect { logs ->
                    _uiState.value = _uiState.value.copy(
                        todayLogs = logs,
                        lastPunchType = determineLastPunchType(logs)
                    )
                }
        }
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(error = null, successMessage = null)
    }

    // ─── HELPERS ──────────────────────────────────────────

    private fun determineLastPunchType(logs: List<AttendanceLog>): PunchType? {
        return logs.firstOrNull()?.type
    }
}
