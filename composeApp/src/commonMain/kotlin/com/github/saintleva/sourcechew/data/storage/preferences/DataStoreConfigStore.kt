package com.github.saintleva.sourcechew.data.storage.preferences

import androidx.datastore.core.DataStore
import com.github.saintleva.sourcechew.domain.repository.ConfigStore
import com.github.saintleva.sourcechew.domain.utils.Lens
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map


class DataStoreConfigStore<T>(
    private val dataStore: DataStore<AppPreferences>,
    private val lens: Lens<AppPreferences, T>
) : ConfigStore<T> {

    override val config: Flow<T> = dataStore.data
        .catch { emit(AppPreferences.default) }
        .map { lens.get(it) }
        .distinctUntilChanged()

    override suspend fun update(updaterBlock: (T) -> T) {
        dataStore.updateData { currentPrefs ->
            val currentT = lens.get(currentPrefs)
            val updatedT = updaterBlock(currentT)
            lens.set(currentPrefs, updatedT)
        }
    }
}