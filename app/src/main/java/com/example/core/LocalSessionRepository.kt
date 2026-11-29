package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.localSessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vusani_local_session"
)

data class LocalVusaniUser(
    val name: String,
    val username: String,
    val picDataUri: String = ""
)

data class LocalSessionState(
    val isGuest: Boolean = false,
    val showLocalSignup: Boolean = false,
    val localUser: LocalVusaniUser? = null
)

class LocalSessionRepository(private val context: Context) {

    private object Keys {
        val IS_GUEST = booleanPreferencesKey("vusani_guest")
        val SHOW_LOCAL_SIGNUP = booleanPreferencesKey("vusani_show_local_signup")
        val LOCAL_NAME = stringPreferencesKey("vusani_local_user_name")
        val LOCAL_USERNAME = stringPreferencesKey("vusani_local_user_username")
        val LOCAL_PIC = stringPreferencesKey("vusani_local_user_pic")
    }

    val sessionStateFlow: Flow<LocalSessionState> = context.localSessionDataStore.data.map { prefs ->
        val name = prefs[Keys.LOCAL_NAME].orEmpty().trim()
        val username = prefs[Keys.LOCAL_USERNAME].orEmpty().trim()
        val pic = prefs[Keys.LOCAL_PIC].orEmpty()
        val localUser = if (name.isNotEmpty() && username.isNotEmpty()) {
            LocalVusaniUser(name = name, username = username, picDataUri = pic)
        } else {
            null
        }
        LocalSessionState(
            isGuest = prefs[Keys.IS_GUEST] ?: false,
            showLocalSignup = prefs[Keys.SHOW_LOCAL_SIGNUP] ?: false,
            localUser = localUser
        )
    }

    suspend fun continueAsGuest() {
        context.localSessionDataStore.edit { prefs ->
            prefs[Keys.IS_GUEST] = true
            prefs[Keys.SHOW_LOCAL_SIGNUP] = false
        }
    }

    suspend fun setShowLocalSignup(show: Boolean) {
        context.localSessionDataStore.edit { prefs ->
            prefs[Keys.SHOW_LOCAL_SIGNUP] = show
        }
    }

    suspend fun createLocalAccount(name: String, username: String, picDataUri: String) {
        val cleanName = name.trim().take(80)
        val cleanUsername = username.trim().removePrefix("@").replace(" ", "_").take(40)
        context.localSessionDataStore.edit { prefs ->
            prefs[Keys.LOCAL_NAME] = cleanName
            prefs[Keys.LOCAL_USERNAME] = cleanUsername
            prefs[Keys.LOCAL_PIC] = picDataUri
            prefs[Keys.IS_GUEST] = false
            prefs[Keys.SHOW_LOCAL_SIGNUP] = false
        }
    }

    suspend fun clearLocalSession() {
        context.localSessionDataStore.edit { prefs ->
            prefs.remove(Keys.IS_GUEST)
            prefs.remove(Keys.SHOW_LOCAL_SIGNUP)
            prefs.remove(Keys.LOCAL_NAME)
            prefs.remove(Keys.LOCAL_USERNAME)
            prefs.remove(Keys.LOCAL_PIC)
        }
    }
}
