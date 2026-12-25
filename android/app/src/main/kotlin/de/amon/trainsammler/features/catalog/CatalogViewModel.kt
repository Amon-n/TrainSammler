package de.amon.trainsammler.features.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.SharedResourceSummary
import de.amon.trainsammler.domain.model.TrainCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface CatalogUiState {
    data object Loading : CatalogUiState

    data class Ready(
        val allTrains: List<CatalogTrain>,
        val summary: SharedResourceSummary,
        val selectedCategory: TrainCategory? = null,
    ) : CatalogUiState {
        val visibleTrains: List<CatalogTrain>
            get() = if (selectedCategory == null) {
                allTrains
            } else {
                allTrains.filter { it.category == selectedCategory }
            }
    }

    data class Error(val message: String) : CatalogUiState
}

class CatalogViewModel(
    private val repository: SharedCatalogRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow<CatalogUiState>(CatalogUiState.Loading)
    val uiState: StateFlow<CatalogUiState> = _uiState.asStateFlow()

    init {
        loadCatalog()
    }

    fun selectCategory(category: TrainCategory?) {
        _uiState.update { current ->
            if (current is CatalogUiState.Ready) {
                current.copy(selectedCategory = category)
            } else {
                current
            }
        }
    }

    private fun loadCatalog() {
        viewModelScope.launch {
            runCatching { repository.loadCatalogSnapshot() }
                .onSuccess { snapshot ->
                    _uiState.value = CatalogUiState.Ready(
                        allTrains = snapshot.trains,
                        summary = snapshot.summary,
                    )
                }
                .onFailure { error ->
                    _uiState.value = CatalogUiState.Error(
                        error.message ?: "Katalog konnte nicht aus shared/ geladen werden.",
                    )
                }
        }
    }

    companion object {
        fun factory(repository: SharedCatalogRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(CatalogViewModel::class.java)) {
                        "Unbekannte ViewModel-Klasse: ${modelClass.name}"
                    }
                    return CatalogViewModel(repository) as T
                }
            }
    }
}
