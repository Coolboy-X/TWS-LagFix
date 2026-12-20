package com.latencyremover.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

/**
 * The single preference store: onboarding completion only. Call mode keeps no
 * history and no audio data, so there is nothing else to persist.
 */
val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")
