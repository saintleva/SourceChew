package com.github.saintleva.sourcechew.data.storage

import androidx.datastore.core.DataStore
import com.github.saintleva.sourcechew.data.storage.preferences.AppPreferences
import com.github.saintleva.sourcechew.data.storage.preferences.DataStoreConfigStore
import com.github.saintleva.sourcechew.domain.models.AppSettings
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

class DataStoreConfigStoreTest : FunSpec({

    test("config catches DataStore exceptions and emits default AppPreferences") {
        val failingDataStore = object : DataStore<AppPreferences> {
            override val data: Flow<AppPreferences> = flow {
                throw IllegalStateException("DataStore read error")
            }
            override suspend fun updateData(transform: suspend (t: AppPreferences) -> AppPreferences): AppPreferences {
                error("Not needed for this test")
            }
        }

        val configStore = DataStoreConfigStore(
            dataStore = failingDataStore,
            lens = AppPreferences.AppSettingsLens
        )

        val settings = configStore.config.first()
        settings shouldBe AppSettings.default
    }
})
