package com.attendance.app.viewmodel

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.attendance.app.model.AttendanceLog
import com.attendance.app.model.OfficeGeofence
import com.attendance.app.repository.FirestoreRepository
import com.attendance.app.repository.LocationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

// ─── UI State ─────────────────────────────────────────────

data class AdminUiState(
    // Geofence form
    val latitudeInput: String = "",
    val longitudeInput: String = "",
    val radiusInput: String = "50",
    val locationNameInput: String = "Office",

    // Current geofence
    val currentGeofence: OfficeGeofence = OfficeGeofence(),

    // Admin's live location (buat "Use My Location")
    val adminLocation: Location? = null,

    // Attendance feed
    val attendanceFeed: List<AttendanceLog> = emptyList(),

    // UI state
    val isLoading: Boolean = false,
    val isUpdating: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null
)

// ─── ViewModel ────────────────────────────────────────────

class AdminViewModel(application: Application) : AndroidViewModel(application) {

    private val firestoreRepo = FirestoreRepository()
    private val locationRepo = LocationRepository(application)

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    init {
        loadCurrentGeofence()
        loadAttendanceFeed()
        loadAdminLocation()
    }

    // ─── GEOFENCE ─────────────────────────────────────────

    private var formInitialized = false

    private fun loadCurrentGeofence() {
        viewModelScope.launch {
            firestoreRepo.observeGeofence()
                .catch { e ->
                    _uiState.value = _uiState.value.copy(
                        error = "Failed to load geofence: ${e.localizedMessage}"
                    )
                }
                .collectLatest { geofence ->
                    // Populate form HANYA di first load, lalu biarkan user edit bebas
                    if (!formInitialized && geofence.latitude != 0.0) {
                        formInitialized = true
                        _uiState.value = _uiState.value.copy(
                            currentGeofence = geofence,
                            latitudeInput = geofence.latitude.toString(),
                            longitudeInput = geofence.longitude.toString(),
                            radiusInput = geofence.radiusInMeters.toInt().toString(),
                            locationNameInput = geofence.locationName
                        )
                    } else {
                        _uiState.value = _uiState.value.copy(currentGeofence = geofence)
                    }
                }
        }
    }

    fun updateLatitude(value: String) {
        _uiState.value = _uiState.value.copy(latitudeInput = value)
    }

    fun updateLongitude(value: String) {
        _uiState.value = _uiState.value.copy(longitudeInput = value)
    }

    fun updateRadius(value: String) {
        _uiState.value = _uiState.value.copy(radiusInput = value)
    }

    fun updateLocationName(value: String) {
        _uiState.value = _uiState.value.copy(locationNameInput = value)
    }

    /** Populate lat/lng pakai GPS admin saat ini */
    fun useMyCurrentLocation() {
        val location = _uiState.value.adminLocation ?: run {
            _uiState.value = _uiState.value.copy(
                error = "GPS signal not available. Please wait for location fix."
            )
            return
        }

        _uiState.value = _uiState.value.copy(
            latitudeInput = location.latitude.toString(),
            longitudeInput = location.longitude.toString(),
            error = null
        )
    }

    fun updateGeofence() {
        val state = _uiState.value

        val lat = state.latitudeInput.toDoubleOrNull()
        val lng = state.longitudeInput.toDoubleOrNull()
        val radius = state.radiusInput.toFloatOrNull()

        if (lat == null || lng == null || radius == null || radius <= 0f) {
            _uiState.value = state.copy(error = "Please enter valid numbers for all fields.")
            return
        }
        if (radius > 2000f) {
            _uiState.value = state.copy(error = "Radius terlalu besar (max 2000m).")
            return
        }
        if (state.locationNameInput.isBlank()) {
            _uiState.value = state.copy(error = "Location name is required.")
            return
        }

        viewModelScope.launch {
            // Role check — hanya SUPER_ADMIN
            val uid = firestoreRepo.getCurrentUserId()
            if (uid != null) {
                val userResult = firestoreRepo.fetchUser(uid)
                if (userResult.isFailure || userResult.getOrNull()?.role != com.attendance.app.model.UserRole.SUPER_ADMIN) {
                    _uiState.value = state.copy(error = "Unauthorized: admin access required.")
                    return@launch
                }
            }

            _uiState.value = state.copy(isUpdating = true, error = null)

            val geofence = OfficeGeofence(
                latitude = lat, longitude = lng, radiusInMeters = radius,
                locationName = state.locationNameInput.trim(),
                updatedBy = uid ?: "unknown",
                updatedAt = System.currentTimeMillis()
            )

            firestoreRepo.updateGeofence(geofence)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(isUpdating = false,
                        successMessage = "Geofence updated successfully!")
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(isUpdating = false,
                        error = "Failed to update: ${e.localizedMessage}")
                }
        }
    }

    // ─── ATTENDANCE FEED ──────────────────────────────────

    private fun loadAttendanceFeed() {
        viewModelScope.launch {
            firestoreRepo.observeAllAttendance()
                .catch { e ->
                    _uiState.value = _uiState.value.copy(
                        error = "Failed to load feed: ${e.localizedMessage}"
                    )
                }
                .collectLatest { logs ->
                    _uiState.value = _uiState.value.copy(attendanceFeed = logs)
                }
        }
    }

    // ─── ADMIN LOCATION ───────────────────────────────────

    private fun loadAdminLocation() {
        viewModelScope.launch {
            locationRepo.observeLocation()
                .catch { e ->
                    _uiState.value = _uiState.value.copy(
                        error = "GPS unavailable: ${e.localizedMessage}"
                    )
                }
                .collectLatest { location ->
                    _uiState.value = _uiState.value.copy(adminLocation = location)
                }
        }
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(error = null, successMessage = null)
    }
}
