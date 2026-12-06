package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.InvestigationResult
import com.example.data.model.SavedInvestigation
import com.example.data.repository.InvestigationRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val CASEBOOK_TAG = "CasebookVM"

sealed interface CasebookUiState {
    data object Loading : CasebookUiState
    data class Success(val items: List<SavedInvestigation>) : CasebookUiState
    data class Error(val message: String) : CasebookUiState
}

class CasebookViewModel(
    private val repository: InvestigationRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    val casebookState: StateFlow<CasebookUiState> = repository.observeSavedInvestigations(currentUserId)
        .map<List<SavedInvestigation>, CasebookUiState> { items ->
            val sorted = items.sortedWith(
                compareByDescending<SavedInvestigation> { it.pinned }
                    .thenByDescending { it.createdAt?.seconds ?: 0L },
            )
            CasebookUiState.Success(sorted)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(CASEBOOK_TAG, "Error observing casebook", rootError)
            emit(CasebookUiState.Error(rootError.localizedMessage ?: "Failed to load Casebook."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = CasebookUiState.Loading,
        )

    fun saveInvestigation(
        result: InvestigationResult,
        onSaved: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (result.savedId != null || _isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.saveInvestigation(currentUserId, result)
            _isSaving.value = false
            res.fold(
                onSuccess = { docId -> onSaved(docId) },
                onFailure = { error ->
                    onError(error.localizedMessage ?: "Could not save dossier.")
                },
            )
        }
    }

    fun togglePin(
        saved: SavedInvestigation,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            repository.togglePinned(currentUserId, saved.id, !saved.pinned).onFailure { error ->
                onError(error.localizedMessage ?: "Failed to update pin.")
            }
        }
    }

    fun renameInvestigation(
        saved: SavedInvestigation,
        newTitle: String,
        onRenamed: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val clean = newTitle.trim().take(240)
        if (clean.isBlank()) {
            onError("Title cannot be empty.")
            return
        }
        viewModelScope.launch {
            repository.renameInvestigation(currentUserId, saved.id, clean).fold(
                onSuccess = { onRenamed() },
                onFailure = { error ->
                    onError(error.localizedMessage ?: "Failed to rename search.")
                },
            )
        }
    }

    fun deleteInvestigation(
        saved: SavedInvestigation,
        onDeleted: () -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            repository.deleteInvestigation(currentUserId, saved.id).fold(
                onSuccess = { onDeleted() },
                onFailure = { error ->
                    onError(error.localizedMessage ?: "Failed to delete dossier.")
                },
            )
        }
    }
}
