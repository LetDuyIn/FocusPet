package com.midterm.petfocus

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.midterm.petfocus.data.AppDatabase
import com.midterm.petfocus.data.Backup
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Kiểm tra bước xác thực file khi khôi phục bản sao lưu. */
@RunWith(AndroidJUnit4::class)
class BackupTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun fileKhongPhaiSqlite_thiBaoLoi() {
        val f = File(context.cacheDir, "fake.db").apply { writeText("day khong phai database, chi la chu thoi nhe") }
        assertNotNull(Backup.validate(f))
        f.delete()
    }

    @Test fun databaseCuaApp_thiHopLe() = runBlocking {
        val db = AppDatabase.get(context)
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        val copy = File(context.cacheDir, "copy.db")
        context.getDatabasePath(AppDatabase.NAME).copyTo(copy, overwrite = true)
        assertNull(Backup.validate(copy))
        copy.delete()
        Unit
    }
}
