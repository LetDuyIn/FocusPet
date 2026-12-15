package com.midterm.petfocus.data

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.midterm.petfocus.logic.GameRules

/**
 * Cài đặt của người dùng, lưu bằng SharedPreferences (đủ cho vài giá trị đơn giản).
 * Đọc trực tiếp mỗi lần dùng nên đổi xong là có hiệu lực ngay, không cần khởi động lại.
 */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Cách mèo gọi người chơi trong lời thoại. */
    var ownerName: String
        get() = prefs.getString("owner_name", null)?.takeIf { it.isNotBlank() } ?: DEFAULT_OWNER
        set(v) = prefs.edit().putString("owner_name", v.trim().take(12)).apply()

    /** 0 = theo hệ thống, 1 = sáng, 2 = tối. */
    var themeMode: Int
        get() = prefs.getInt("theme_mode", 0)
        set(v) { prefs.edit().putInt("theme_mode", v).apply(); applyTheme() }

    var defaultFocusMinutes: Int
        get() = prefs.getInt("focus_minutes", 25)
        set(v) = prefs.edit().putInt("focus_minutes", v).apply()

    var shortBreakMinutes: Int
        get() = prefs.getInt("short_break", GameRules.SHORT_BREAK_MINUTES)
        set(v) = prefs.edit().putInt("short_break", v).apply()

    var longBreakMinutes: Int
        get() = prefs.getInt("long_break", GameRules.LONG_BREAK_MINUTES)
        set(v) = prefs.edit().putInt("long_break", v).apply()

    /** Số giây được rời app khi đang tập trung trước khi bị tính thua (0 = thua ngay). */
    var leaveGraceSeconds: Int
        get() = prefs.getInt("leave_grace", (GameRules.LEAVE_GRACE_MS / 1000).toInt())
        set(v) = prefs.edit().putInt("leave_grace", v).apply()

    var vibrateOnFinish: Boolean
        get() = prefs.getBoolean("vibrate", true)
        set(v) = prefs.edit().putBoolean("vibrate", v).apply()

    var remindersEnabled: Boolean
        get() = prefs.getBoolean("reminders", true)
        set(v) = prefs.edit().putBoolean("reminders", v).apply()

    /** Giờ yên lặng, -1 = tắt. Ví dụ 22 → 7: không nhắc từ 22:00 tới 07:00. */
    var quietStart: Int
        get() = prefs.getInt("quiet_start", 22)
        set(v) = prefs.edit().putInt("quiet_start", v).apply()

    var quietEnd: Int
        get() = prefs.getInt("quiet_end", 7)
        set(v) = prefs.edit().putInt("quiet_end", v).apply()

    var dueReminder: Boolean
        get() = prefs.getBoolean("due_reminder", true)
        set(v) = prefs.edit().putBoolean("due_reminder", v).apply()

    fun applyTheme() {
        AppCompatDelegate.setDefaultNightMode(
            when (themeMode) {
                1 -> AppCompatDelegate.MODE_NIGHT_NO
                2 -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }

    companion object {
        const val DEFAULT_OWNER = "Sen"
    }
}
