package com.github.saintleva.sourcechew.domain.repository

import kotlinx.coroutines.flow.Flow


interface ConfigStore<T> {
    val config: Flow<T>
    suspend fun update(updater: (T) -> T)
}