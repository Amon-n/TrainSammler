package de.amon.trainsammler.features.catalog

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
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
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val initialCategory: TrainCategory? = savedStateHandle
        .get<String>(KEY_SELECTED_CATEGORY)
        ?.let { stored -> TrainCategory.entries.firstOrNull { it.jsonValue == stored } }

    private val _uiState = MutableStateFlow<CatalogUiState>(CatalogUiState.Loading)
    val uiState: StateFlow<CatalogUiState> = _uiState.asStateFlow()

    init {
        loadCatalog()
    }

    fun selectCategory(category: TrainCategory?) {
        savedStateHandle[KEY_SELECTED_CATEGORY] = category?.jsonValue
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
                    val restoredCategory = savedStateHandle
                        .get<String>(KEY_SELECTED_CATEGORY)
                        ?.let { stored -> TrainCategory.entries.firstOrNull { it.jsonValue == stored } }
                        ?: initialCategory
                    _uiState.value = CatalogUiState.Ready(
                        allTrains = snapshot.trains,
                        summary = snapshot.summary,
                        selectedCategory = restoredCategory,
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
        const val KEY_SELECTED_CATEGORY = "selected_category"

        fun factory(repository: SharedCatalogRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(
                    modelClass: Class<T>,
                    extras: CreationExtras,
                ): T {
                    require(modelClass.isAssignableFrom(CatalogViewModel::class.java)) {
                        "Unbekannte ViewModel-Klasse: ${modelClass.name}"
                    }
                    return CatalogViewModel(
                        repository = repository,
                        savedStateHandle = extras.createSavedStateHandle(),
                    ) as T
                }
            }
    }
}
