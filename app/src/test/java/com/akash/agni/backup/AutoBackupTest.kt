package com.akash.agni.backup

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.akash.agni.TestDb
import com.akash.agni.data.Backup
import com.akash.agni.data.Food
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class AutoBackupTest {
    @get:Rule
    val test = TestDb()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun runsWeeklyWhenTheBatteryIsNotLow() {
        val spec = AutoBackup.request().workSpec
        assertEquals(TimeUnit.DAYS.toMillis(7), spec.intervalDuration)
        assertTrue(spec.constraints.requiresBatteryNotLow())
        assertEquals(BackupWorker::class.java.name, spec.workerClassName)
    }

    @Test
    fun theSettingsSurviveARestoreOfAnOlderExport() = runBlocking {
        test.db.foods().insert(Food(name = "Dal", unit = "bowl", kcal = 100.0, protein = 6.0, carbs = 12.0, fat = 2.0, category = "Home"))
        val backup = Backup(context, test.db, test.settings)
        val export = ByteArrayOutputStream().also { backup.export(it) }.toByteArray()
        val chosen = AutoBackupState(on = true, folder = "content://folder", folderName = "Backups", lastDay = 5)
        test.settings.updateAutoBackup { chosen }

        backup.restore(export.inputStream())

        assertEquals(chosen, test.settings.autoBackup.first())
    }

    @Test
    fun theRealExportPassesTheReadBack() = runBlocking {
        test.db.foods().insert(Food(name = "Dal", unit = "bowl", kcal = 100.0, protein = 6.0, carbs = 12.0, fat = 2.0, category = "Home"))
        val backup = Backup(context, test.db, test.settings)
        val folder = FakeFolder()
        writeBackup(
            folder, LocalDate.of(2026, 12, 23),
            write = { backup.export(it) },
            verify = { input, written -> backup.inspect(input).let { it.canRestore && it.summary == written } },
        )
        assertTrue(folder.text("agni-2026-12-23.json")!!.contains("Dal"))
    }
}
