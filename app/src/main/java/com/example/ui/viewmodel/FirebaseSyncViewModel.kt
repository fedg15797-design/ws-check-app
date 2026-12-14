package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.CheckBackup
import com.example.data.firebase.CloudNote
import com.example.data.firebase.CloudUiState
import com.example.data.firebase.FirestoreSyncRepository
import com.example.data.firebase.UserCloudProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FirebaseActionState(
    val busy: Boolean = false,
    val message: String? = null,
    val error: String? = null
)

class FirebaseSyncViewModel(
    private val repository: FirestoreSyncRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _actionState = MutableStateFlow(FirebaseActionState())
    val actionState: StateFlow<FirebaseActionState> = _actionState.asStateFlow()

    val profileState: StateFlow<CloudUiState<UserCloudProfile?>> =
        repository.observeProfile(currentUserId)
            .map<UserCloudProfile?, CloudUiState<UserCloudProfile?>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing profile", rootError)
                emit(CloudUiState.Error(rootError.message ?: "Failed to load cloud profile"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CloudUiState.Loading
            )

    val backupsState: StateFlow<CloudUiState<List<CheckBackup>>> =
        repository.observeCheckBackups(currentUserId)
            .map<List<CheckBackup>, CloudUiState<List<CheckBackup>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing backups", rootError)
                emit(CloudUiState.Error(rootError.message ?: "Failed to load check backups"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CloudUiState.Loading
            )

    val notesState: StateFlow<CloudUiState<List<CloudNote>>> =
        repository.observeCloudNotes(currentUserId)
            .map<List<CloudNote>, CloudUiState<List<CloudNote>>> { list ->
                val sorted = list.sortedWith(
                    compareByDescending<CloudNote> { it.pinned }
                        .thenByDescending { it.updatedAt?.seconds ?: 0L }
                )
                CloudUiState.Success(sorted)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud notes", rootError)
                emit(CloudUiState.Error(rootError.message ?: "Failed to load cloud notes"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CloudUiState.Loading
            )

    fun clearFeedback() {
        _actionState.update { it.copy(message = null, error = null) }
    }

    fun syncProfile(
        displayName: String,
        email: String,
        waUsername: String?,
        waUserId: String?,
        language: String,
        themeMode: String,
        successMsg: String
    ) {
        viewModelScope.launch {
            _actionState.update { it.copy(busy = true, message = null, error = null) }
            repository.upsertUserProfile(
                userId = currentUserId,
                displayName = displayName,
                email = email,
                waUsername = waUsername,
                waUserId = waUserId,
                language = language,
                themeMode = themeMode
            ).onSuccess {
                _actionState.update { it.copy(busy = false, message = successMsg) }
            }.onFailure { e ->
                _actionState.update { it.copy(busy = false, error = e.localizedMessage ?: "Sync failed") }
            }
        }
    }

    fun saveCheckBackup(
        title: String,
        checkedAt: String,
        hasWa: List<String>,
        noWa: List<String>,
        errorCount: Int,
        note: String?,
        successMsg: String
    ) {
        viewModelScope.launch {
            _actionState.update { it.copy(busy = true, message = null, error = null) }
            repository.saveCheckBackup(
                userId = currentUserId,
                title = title,
                checkedAt = checkedAt,
                hasWa = hasWa,
                noWa = noWa,
                errorCount = errorCount,
                note = note
            ).onSuccess {
                _actionState.update { it.copy(busy = false, message = successMsg) }
            }.onFailure { e ->
                _actionState.update { it.copy(busy = false, error = e.localizedMessage ?: "Backup failed") }
            }
        }
    }

    fun updateBackup(backupId: String, title: String, note: String, successMsg: String) {
        viewModelScope.launch {
            _actionState.update { it.copy(busy = true, message = null, error = null) }
            repository.updateCheckBackup(currentUserId, backupId, title, note)
                .onSuccess { _actionState.update { it.copy(busy = false, message = successMsg) } }
                .onFailure { e -> _actionState.update { it.copy(busy = false, error = e.localizedMessage ?: "Update failed") } }
        }
    }

    fun deleteBackup(backupId: String) {
        viewModelScope.launch {
            _actionState.update { it.copy(busy = true, message = null, error = null) }
            repository.deleteCheckBackup(currentUserId, backupId)
                .onSuccess { _actionState.update { it.copy(busy = false) } }
                .onFailure { e -> _actionState.update { it.copy(busy = false, error = e.localizedMessage ?: "Delete failed") } }
        }
    }

    fun addNote(title: String, content: String, category: String, pinned: Boolean, successMsg: String) {
        viewModelScope.launch {
            _actionState.update { it.copy(busy = true, message = null, error = null) }
            repository.addCloudNote(currentUserId, title, content, category, pinned)
                .onSuccess { _actionState.update { it.copy(busy = false, message = successMsg) } }
                .onFailure { e -> _actionState.update { it.copy(busy = false, error = e.localizedMessage ?: "Save failed") } }
        }
    }

    fun updateNote(noteId: String, title: String, content: String, category: String, pinned: Boolean, successMsg: String) {
        viewModelScope.launch {
            _actionState.update { it.copy(busy = true, message = null, error = null) }
            repository.updateCloudNote(currentUserId, noteId, title, content, category, pinned)
                .onSuccess { _actionState.update { it.copy(busy = false, message = successMsg) } }
                .onFailure { e -> _actionState.update { it.copy(busy = false, error = e.localizedMessage ?: "Update failed") } }
        }
    }

    fun toggleNotePinned(noteId: String, pinned: Boolean) {
        viewModelScope.launch {
            repository.toggleCloudNotePinned(currentUserId, noteId, pinned)
                .onFailure { e -> _actionState.update { it.copy(error = e.localizedMessage ?: "Update failed") } }
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            _actionState.update { it.copy(busy = true, message = null, error = null) }
            repository.deleteCloudNote(currentUserId, noteId)
                .onSuccess { _actionState.update { it.copy(busy = false) } }
                .onFailure { e -> _actionState.update { it.copy(busy = false, error = e.localizedMessage ?: "Delete failed") } }
        }
    }

    private companion object {
        const val TAG = "FirebaseSyncVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
