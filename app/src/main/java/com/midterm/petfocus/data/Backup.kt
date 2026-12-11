package com.midterm.petfocus.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Sao lưu / khôi phục bằng cách chép nguyên file database SQLite.
 * Bản sao lưu từ phiên bản cũ hơn vẫn mở được vì Room tự chạy migration khi mở lại.
 */
object Backup {

    /** Ghi toàn bộ dữ liệu ra [uri] (file người dùng chọn). */
    suspend fun export(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val db = AppDatabase.get(context)
        // Đẩy hết dữ liệu đang nằm trong file WAL vào file chính trước khi chép
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        val file = context.getDatabasePath(AppDatabase.NAME)
        context.contentResolver.openOutputStream(uri, "wt")!!.use { out ->
            file.inputStream().use { it.copyTo(out) }
        }
    }

    /**
     * Kiểm tra [uri] có phải bản sao lưu FocusPet hợp lệ rồi ghi đè dữ liệu hiện tại.
     * Trả về thông báo lỗi, hoặc null nếu thành công (khi đó cần khởi động lại app).
     */
    suspend fun restore(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        val temp = File(context.cacheDir, "restore.db")
        try {
            context.contentResolver.openInputStream(uri)!!.use { input ->
                temp.outputStream().use { input.copyTo(it) }
            }
            validate(temp)?.let { return@withContext it }

            AppDatabase.closeInstance()
            val target = context.getDatabasePath(AppDatabase.NAME)
            File(target.path + "-wal").delete()
            File(target.path + "-shm").delete()
            temp.copyTo(target, overwrite = true)
            null
        } catch (e: Exception) {
            "Không đọc được file: ${e.message ?: "lỗi không rõ"}"
        } finally {
            temp.delete()
        }
    }

    /** File phải là SQLite, có bảng pet và phiên bản không mới hơn app đang chạy. */
    internal fun validate(file: File): String? {
        val header = ByteArray(16)
        file.inputStream().use { if (it.read(header) < 16) return "File quá nhỏ, không phải bản sao lưu." }
        if (String(header, Charsets.US_ASCII) != "SQLite format 3\u0000") return "Đây không phải bản sao lưu FocusPet."
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            if (db.version !in 1..AppDatabase.VERSION) return "Bản sao lưu từ phiên bản app mới hơn, hãy cập nhật app."
            db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='pet'", null).use {
                if (!it.moveToFirst()) return "Đây không phải bản sao lưu FocusPet."
            }
        }
        return null
    }
}
