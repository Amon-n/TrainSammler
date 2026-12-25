package de.amon.trainsammler

import androidx.lifecycle.SavedStateHandle
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.features.catalog.CatalogUiState
import de.amon.trainsammler.features.catalog.CatalogViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createRepository(): SharedCatalogRepository {
        val loader = SharedResourceLoader(FileSystemSharedAssetSource(generatedSharedAssetsDir()))
        return SharedCatalogRepository(loader = loader, ioDispatcher = testDispatcher)
    }

    @Test
    fun selectCategory_filtersTrainsAndPersistsInSavedStateHandle() = runTest {
        val handle = SavedStateHandle()
        val viewModel = CatalogViewModel(repository = createRepository(), savedStateHandle = handle)
        advanceUntilIdle()

        val initial = viewModel.uiState.value as CatalogUiState.Ready
        assertEquals(null, initial.selectedCategory)
        assertEquals(initial.allTrains.size, initial.visibleTrains.size)

        viewModel.selectCategory(TrainCategory.HIGH_SPEED)
        val filtered = viewModel.uiState.value as CatalogUiState.Ready
        assertEquals(TrainCategory.HIGH_SPEED, filtered.selectedCategory)
        assertEquals(TrainCategory.HIGH_SPEED.jsonValue, handle.get<String>(CatalogViewModel.KEY_SELECTED_CATEGORY))
        assertTrue(filtered.visibleTrains.isNotEmpty())
        assertTrue(filtered.visibleTrains.all { it.category == TrainCategory.HIGH_SPEED })

        viewModel.selectCategory(null)
        assertEquals(null, handle.get<String>(CatalogViewModel.KEY_SELECTED_CATEGORY))
    }

    @Test
    fun savedStateHandle_restoresCategoryAfterProcessDeath() = runTest {
        val restoredHandle = SavedStateHandle(
            mapOf(CatalogViewModel.KEY_SELECTED_CATEGORY to TrainCategory.S_BAHN.jsonValue),
        )
        val viewModel = CatalogViewModel(repository = createRepository(), savedStateHandle = restoredHandle)
        advanceUntilIdle()

        val ready = viewModel.uiState.value as CatalogUiState.Ready
        assertEquals(TrainCategory.S_BAHN, ready.selectedCategory)
        assertTrue(ready.visibleTrains.isNotEmpty())
        assertTrue(ready.visibleTrains.all { it.category == TrainCategory.S_BAHN })
    }
}
