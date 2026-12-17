package com.example.i18n

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dukaanDataStore: DataStore<Preferences> by preferencesDataStore(name = "dukaan_prefs")

class LanguagePreferences(private val context: Context) {
    private val isHindiKey = booleanPreferencesKey("is_hindi")

    val languageFlow: Flow<AppLanguage> = context.dukaanDataStore.data.map { prefs ->
        if (prefs[isHindiKey] == true) AppLanguage.HI else AppLanguage.EN
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dukaanDataStore.edit { prefs ->
            prefs[isHindiKey] = (language == AppLanguage.HI)
        }
    }
}
