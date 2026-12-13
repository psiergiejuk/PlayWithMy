package com.playwithmy.app.online

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.onlineDataStore by preferencesDataStore(name = "playwithmy_online_prefs")

data class OnlineProfile(
    val userId: String = "",
    val displayName: String = "",
    val authToken: String = "",
    val status: String = "NONE" // NONE, PENDING, APPROVED, BLOCKED
) {
    val isRegistered: Boolean get() = authToken.isNotBlank() && userId.isNotBlank()
    val isApproved: Boolean get() = status == "APPROVED"
}

class OnlineRepository(private val context: Context) {
    private object Keys {
        val USER_ID = stringPreferencesKey("online_user_id")
        val DISPLAY_NAME = stringPreferencesKey("online_display_name")
        val AUTH_TOKEN = stringPreferencesKey("online_auth_token")
        val STATUS = stringPreferencesKey("online_status")
    }

    val profileFlow: Flow<OnlineProfile> = context.onlineDataStore.data.map { prefs ->
        OnlineProfile(
            userId = prefs[Keys.USER_ID] ?: "",
            displayName = prefs[Keys.DISPLAY_NAME] ?: "",
            authToken = prefs[Keys.AUTH_TOKEN] ?: "",
            status = prefs[Keys.STATUS] ?: "NONE"
        )
    }

    suspend fun saveProfile(profile: OnlineProfile) {
        context.onlineDataStore.edit { prefs ->
            prefs[Keys.USER_ID] = profile.userId
            prefs[Keys.DISPLAY_NAME] = profile.displayName
            prefs[Keys.AUTH_TOKEN] = profile.authToken
            prefs[Keys.STATUS] = profile.status
        }
    }

    suspend fun updateStatus(status: String) {
        context.onlineDataStore.edit { prefs ->
            prefs[Keys.STATUS] = status
        }
    }

    suspend fun clearProfile() {
        context.onlineDataStore.edit { it.clear() }
    }
}
