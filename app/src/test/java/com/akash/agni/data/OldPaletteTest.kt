package com.akash.agni.data

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** Settings files and exports from before the palettes were removed still hold a "palette" key. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class OldPaletteTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val file = File(context.filesDir, "old-palette.preferences_pb")
    private val store = SettingsStore(PreferenceDataStoreFactory.create(scope = scope) { file })

    @After
    fun close() {
        scope.cancel()
        file.delete()
    }

    @Test
    fun aStoredPaletteIsIgnoredAndTheRestIsRead() = runBlocking {
        store.importRaw(mapOf("palette" to "VOLT", "theme" to "DARK", "age" to 41))
        val s = store.settings.first()
        assertEquals(ThemeMode.DARK, s.themeMode)
        assertEquals(41, s.age)

        store.update { it.copy(age = 42) }
        assertEquals(42, store.settings.first().age)
        assertEquals(ThemeMode.DARK, store.settings.first().themeMode)
    }
}
