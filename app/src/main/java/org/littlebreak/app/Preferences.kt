package org.littlebreak.app

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.IOException

internal data class Options(
    val minutes: Int = 20,
    val prompt: String = "抬头看看远处",
    val pet: Int = 0,
    val custom: Boolean = false,
    val hue: Int = 255,
    val night: Int = -1
)

private val Context.store by preferencesDataStore("little_break")
private val minutesKey = intPreferencesKey("minutes")
private val promptKey = stringPreferencesKey("prompt")
private val petKey = intPreferencesKey("pet")
private val customKey = booleanPreferencesKey("custom")
private val hueKey = intPreferencesKey("hue")
private val nightKey = intPreferencesKey("night")

internal fun Context.options() = store.data.catch {
    if (it is IOException) emit(emptyPreferences()) else throw it
}.map { p ->
    Options((p[minutesKey] ?: 20).coerceIn(1, 180), p[promptKey] ?: Options().prompt,
        (p[petKey] ?: 0).coerceIn(0, 2), p[customKey] ?: false,
        (p[hueKey] ?: 255).coerceIn(0, 359), (p[nightKey] ?: -1).coerceIn(-1, 1))
}

internal class HomeModel(app: Application) : AndroidViewModel(app) {
    val settings = app.options().stateIn(viewModelScope, SharingStarted.Eagerly, Options())
    private val error = MutableStateFlow(false)
    val failed = error.asStateFlow()

    private fun write(update: (MutablePreferences) -> Unit) {
        viewModelScope.launch {
            try {
                getApplication<Application>().store.edit { update(it) }
                error.value = false
            } catch (_: IOException) { error.value = true }
        }
    }

    fun timing(minutes: Int, prompt: String) = write {
        it[minutesKey] = minutes
        it[promptKey] = prompt
    }
    fun theme(index: Int) = write {
        if (index != 3) it[petKey] = index
        it[customKey] = index == 3
    }
    fun tint(hue: Int) = write { it[hueKey] = hue }
    fun night(night: Boolean) = write { it[nightKey] = if (night) 1 else 0 }
}

// Only used when Android re-creates an already-running service.
// A new manual start always clears this marker.
private val mutedKey = longPreferencesKey("muted_local_day")
internal suspend fun Context.savedMute() = store.data.first()[mutedKey]
internal suspend fun Context.saveMute(day: Long?) {
    store.edit { if (day == null) it.remove(mutedKey) else it[mutedKey] = day }
}
