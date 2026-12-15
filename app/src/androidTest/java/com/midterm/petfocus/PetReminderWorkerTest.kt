package com.midterm.petfocus

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.midterm.petfocus.data.AppDatabase
import com.midterm.petfocus.data.PetState
import com.midterm.petfocus.data.User
import com.midterm.petfocus.reminder.PetReminderWorker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Chạy thẳng PetReminderWorker (không chờ WorkManager lên lịch mỗi giờ)
 * để kiểm tra thông báo có hiện ra đúng lúc không.
 */
@RunWith(AndroidJUnit4::class)
class PetReminderWorkerTest {

    @get:Rule val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    private val context = ApplicationProvider.getApplicationContext<FocusPetApp>()
    private val notifications = context.getSystemService(NotificationManager::class.java)

    @Before fun setUp() {
        notifications.cancelAll()
        val db = AppDatabase.get(context)
        // Bắt đầu từ database trống: việc quá hạn còn sót lại cũng sinh ra nhắc nhở
        db.clearAllTables()
        runBlocking {
            db.userDao().insert(User(id = 1L, username = "test", password = "123"))
        }
        context.repository.switchUser(1L)
        context.getSharedPreferences("reminders", Context.MODE_PRIVATE).edit().clear().commit()
        // Tắt giờ yên lặng để test không phụ thuộc giờ chạy
        context.settings.apply {
            remindersEnabled = true
            quietStart = -1
            quietEnd = -1
        }
    }

    @Test fun tatNhacNho_thiKhongGui() {
        context.settings.remindersEnabled = false
        setPet(PetState(userId = 1L, hunger = 5f, lastUpdated = System.currentTimeMillis()))
        runWorker()
        assertFalse(hasReminder())
    }

    private fun setPet(pet: PetState) = runBlocking { AppDatabase.get(context).petDao().upsert(pet) }

    private fun runWorker(): ListenableWorker.Result = runBlocking {
        TestListenableWorkerBuilder<PetReminderWorker>(context).build().doWork()
    }

    private fun hasReminder() = notifications.activeNotifications.any { it.packageName == context.packageName }

    @Test fun meoDoi_thiGuiThongBao() {
        setPet(PetState(userId = 1L, hunger = 5f, lastUpdated = System.currentTimeMillis()))
        assertEquals(ListenableWorker.Result.success(), runWorker())
        assertTrue(hasReminder())
    }

    @Test fun meoKhoe_thiKhongLamPhien() {
        setPet(PetState(userId = 1L, hunger = 90f, happiness = 90f, energy = 90f, cleanliness = 90f, lastUpdated = System.currentTimeMillis()))
        runWorker()
        assertFalse(hasReminder())
    }

    @Test fun vuaNhacXong_thiChoDu3GioMoiNhacTiep() {
        setPet(PetState(userId = 1L, hunger = 5f, lastUpdated = System.currentTimeMillis()))
        runWorker()
        notifications.cancelAll()
        runWorker()
        assertFalse(hasReminder())
    }
}