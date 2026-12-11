package com.midterm.petfocus

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputFilter
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.midterm.petfocus.data.Backup
import com.midterm.petfocus.databinding.ActivitySettingsBinding
import com.midterm.petfocus.databinding.ItemSettingRowBinding
import com.midterm.petfocus.reminder.Reminders
import com.midterm.petfocus.ui.art.ArtIcons
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Màn Cài đặt. Các mục được dựng bằng code từ một layout dòng chung (item_setting_row),
 * mỗi lần đổi giá trị thì dựng lại toàn bộ danh sách cho đơn giản.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var b: ActivitySettingsBinding
    private val app get() = application as FocusPetApp
    private val settings get() = app.settings
    private val repo get() = app.repository

    private val createBackup = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> uri?.let(::exportTo) }

    private val openBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(::confirmRestore)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(b.root)
        ViewCompat.setOnApplyWindowInsetsListener(b.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(top = bars.top, bottom = bars.bottom)
            insets
        }
        b.btnBack.setOnClickListener { finish() }
    }

    override fun onResume() {
        super.onResume()
        build() // quay lại từ cài đặt hệ thống (quyền thông báo) thì cập nhật luôn
    }

    private fun build() {
        lifecycleScope.launch {
            val petName = repo.currentPet().name
            val list = b.settingsList
            list.removeAllViews()

            section("Hồ sơ")
            group {
                row("Tên thú cưng", value = petName) {
                    askText("Đặt tên thú cưng", petName, 20) { lifecycleScope.launch { repo.renamePet(it); build() } }
                }
                row("Mèo gọi bạn là", "Dùng trong lời thoại của mèo", value = settings.ownerName) {
                    askText("Mèo gọi bạn là", settings.ownerName, 12) { settings.ownerName = it; build() }
                }
            }

            section("Giao diện")
            group {
                val themes = listOf("Theo hệ thống", "Sáng", "Tối")
                row("Chế độ màu", value = themes[settings.themeMode]) {
                    choose("Chế độ màu", themes, settings.themeMode) { settings.themeMode = it }
                }
            }

            section("Tập trung")
            group {
                val minutes = listOf(15, 25, 45, 60)
                row("Số phút mặc định", "Áp dụng từ lần mở app tới", value = "${settings.defaultFocusMinutes} phút") {
                    choose("Số phút mặc định", minutes.map { "$it phút" }, minutes.indexOf(settings.defaultFocusMinutes)) {
                        settings.defaultFocusMinutes = minutes[it]; build()
                    }
                }
                val shorts = listOf(3, 5, 10)
                row("Nghỉ ngắn", "Sau mỗi phiên", value = "${settings.shortBreakMinutes} phút") {
                    choose("Nghỉ ngắn", shorts.map { "$it phút" }, shorts.indexOf(settings.shortBreakMinutes)) {
                        settings.shortBreakMinutes = shorts[it]; build()
                    }
                }
                val longs = listOf(10, 15, 20, 30)
                row("Nghỉ dài", "Sau mỗi 4 phiên trong ngày", value = "${settings.longBreakMinutes} phút") {
                    choose("Nghỉ dài", longs.map { "$it phút" }, longs.indexOf(settings.longBreakMinutes)) {
                        settings.longBreakMinutes = longs[it]; build()
                    }
                }
                val graces = listOf(0, 5, 10, 30)
                val graceLabel = { s: Int -> if (s == 0) "Không cho" else "$s giây" }
                row("Được rời app", "Quá thời gian này khi đang tập trung là thua", value = graceLabel(settings.leaveGraceSeconds)) {
                    choose("Được rời app bao lâu?", graces.map(graceLabel), graces.indexOf(settings.leaveGraceSeconds)) {
                        settings.leaveGraceSeconds = graces[it]; build()
                    }
                }
                toggle("Rung khi hết giờ", "Hết phiên tập trung hoặc hết giờ nghỉ", settings.vibrateOnFinish) {
                    settings.vibrateOnFinish = it
                }
            }

            section("Thông báo")
            group {
                if (!Reminders.canNotify(this@SettingsActivity)) {
                    row("Chưa cấp quyền thông báo", "Bấm để mở cài đặt của điện thoại", value = "Mở") { openNotificationSettings() }
                }
                toggle("Nhắc chăm mèo", "Khi mèo đói, buồn, buồn ngủ hoặc bẩn", settings.remindersEnabled) {
                    settings.remindersEnabled = it
                }
                toggle("Nhắc việc đến hạn hôm nay", null, settings.dueReminder) { settings.dueReminder = it }
                val quiet = listOf(-1 to -1, 21 to 7, 22 to 7, 23 to 8)
                val quietLabel = { p: Pair<Int, Int> -> if (p.first < 0) "Tắt" else "%02d:00–%02d:00".format(p.first, p.second) }
                val current = settings.quietStart to settings.quietEnd
                row("Giờ yên lặng", "Không gửi nhắc nhở trong khoảng này", value = quietLabel(current)) {
                    choose("Giờ yên lặng", quiet.map(quietLabel), quiet.indexOf(current)) {
                        settings.quietStart = quiet[it].first
                        settings.quietEnd = quiet[it].second
                        build()
                    }
                }
            }

            section("Dữ liệu")
            group {
                row("Sao lưu dữ liệu", "Lưu mèo, công việc và lịch sử ra một file") {
                    val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    createBackup.launch("focuspet-$day.db")
                }
                row("Khôi phục từ bản sao lưu", "Thay dữ liệu hiện tại bằng dữ liệu trong file") {
                    openBackup.launch(arrayOf("*/*"))
                }
                row("Xóa hết và chơi lại", "Không hoàn tác được", danger = true) { confirmReset() }
            }

            section("Giới thiệu")
            group {
                row("Luật chơi") { showRules() }
                val version = packageManager.getPackageInfo(packageName, 0).versionName
                row("Phiên bản", value = version ?: "1.0", clickable = false) {}
            }
        }
    }

    // ---------- Dựng giao diện ----------

    private var currentGroup: LinearLayout? = null

    private fun section(title: String) {
        val tv = TextView(this).apply {
            text = title
            setTextAppearance(R.style.FocusPet_Heading)
            setPadding(0, dp(20), 0, dp(8))
        }
        b.settingsList.addView(tv)
    }

    private fun group(content: () -> Unit) {
        val g = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_ink_card)
            // Chừa chỗ cho bóng cứng ở mép phải/dưới
            setPadding(0, dp(2), dp(3), dp(5))
        }
        currentGroup = g
        content()
        // Kẻ vạch mảnh giữa các dòng
        for (i in g.childCount - 1 downTo 1) {
            g.addView(View(this).apply {
                setBackgroundColor(getColor(R.color.paper_line))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
                    marginStart = dp(14); marginEnd = dp(14)
                }
            }, i)
        }
        b.settingsList.addView(g)
        currentGroup = null
    }

    private fun newRow(title: String, summary: String?): ItemSettingRowBinding {
        val r = ItemSettingRowBinding.inflate(LayoutInflater.from(this), currentGroup, false)
        r.rowTitle.text = title
        r.rowSummary.text = summary
        r.rowSummary.isVisible = summary != null
        currentGroup!!.addView(r.root)
        return r
    }

    private fun row(
        title: String,
        summary: String? = null,
        value: String? = null,
        danger: Boolean = false,
        clickable: Boolean = true,
        onClick: () -> Unit
    ) {
        val r = newRow(title, summary)
        r.rowValue.text = value
        r.rowValue.isVisible = value != null
        if (danger) r.rowTitle.setTextColor(getColor(R.color.danger_text))
        if (clickable) r.root.setOnClickListener { onClick() } else r.root.background = null
    }

    private fun toggle(title: String, summary: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
        val r = newRow(title, summary)
        r.rowSwitch.isVisible = true
        r.rowSwitch.isChecked = checked
        r.root.setOnClickListener {
            r.rowSwitch.isChecked = !r.rowSwitch.isChecked
            onChange(r.rowSwitch.isChecked)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // ---------- Hộp thoại ----------

    private fun askText(title: String, current: String, maxLen: Int, onSave: (String) -> Unit) {
        val input = EditText(this).apply {
            setText(current)
            filters = arrayOf(InputFilter.LengthFilter(maxLen))
            setSelection(text.length)
        }
        val box = LinearLayout(this).apply {
            setPadding(dp(22), dp(4), dp(22), 0)
            addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setView(box)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Lưu") { _, _ ->
                input.text.toString().trim().takeIf { it.isNotEmpty() }?.let(onSave)
            }
            .show()
    }

    private fun choose(title: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setSingleChoiceItems(options.toTypedArray(), selected) { d, which ->
                d.dismiss()
                onPick(which)
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun openNotificationSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        }
        startActivity(intent)
    }

    private fun showRules() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Luật chơi")
            .setMessage(
                ArtIcons.art(
                    this,
                    "• Làm xong việc được xu và EXP. Việc càng khó thưởng càng nhiều, trễ hạn chỉ nhận một nửa.\n\n" +
                        "• Tập trung không rời app: mỗi phút 1 🪙 và 2 EXP, từ 45 phút được thêm 20%. " +
                        "Tắt màn hình thì không sao, mở app khác quá thời gian cho phép là thua.\n\n" +
                        "• Chỉ số của mèo giảm dần theo thời gian thật. Dùng xu để cho ăn, tắm; nựng và ngủ thì miễn phí.\n\n" +
                        "• Bỏ đói quá lâu thì mèo giận: chỉ nhận nửa EXP cho tới khi được cho ăn.\n\n" +
                        "• Đủ EXP thì lên cấp, mèo lớn dần qua 4 giai đoạn và có phụ kiện mới.\n\n" +
                        "• Mỗi ngày có 3 việc nhỏ và quà điểm danh. Giữ chuỗi ngày để mở thêm tem."
                )
            )
            .setPositiveButton("Đã hiểu", null)
            .show()
    }

    // ---------- Dữ liệu ----------

    private fun exportTo(uri: Uri) {
        lifecycleScope.launch {
            val msg = runCatching { Backup.export(this@SettingsActivity, uri) }
                .fold({ "Đã sao lưu xong" }, { "Không sao lưu được: ${it.message}" })
            Snackbar.make(b.root, msg, Snackbar.LENGTH_LONG).show()
        }
    }

    private fun confirmRestore(uri: Uri) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Khôi phục bản sao lưu?")
            .setMessage("Toàn bộ dữ liệu hiện tại sẽ bị thay bằng dữ liệu trong file. App sẽ tự mở lại sau khi khôi phục.")
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Khôi phục") { _, _ ->
                lifecycleScope.launch {
                    val error = Backup.restore(this@SettingsActivity, uri)
                    if (error != null) Snackbar.make(b.root, error, Snackbar.LENGTH_LONG).show() else restartApp()
                }
            }
            .show()
    }

    private fun confirmReset() {
        lifecycleScope.launch {
            val tasks = repo.tasks.first().size
            MaterialAlertDialogBuilder(this@SettingsActivity)
                .setTitle("Xóa hết và chơi lại?")
                .setMessage("Mèo, $tasks công việc, lịch sử tập trung, đồ đã mua và tem sẽ bị xóa vĩnh viễn. Không hoàn tác được. Nên sao lưu trước nếu muốn giữ lại.")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xóa hết") { _, _ ->
                    lifecycleScope.launch {
                        repo.resetAll()
                        // Cho màn chào và điểm danh chạy lại như lần đầu
                        getSharedPreferences("app", MODE_PRIVATE).edit().clear().commit() // ghi ngay vì app sắp khởi động lại
                        restartApp()
                    }
                }
                .show()
        }
    }

    /** Mở lại app từ đầu để database và màn hình đọc dữ liệu mới. */
    private fun restartApp() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        startActivity(intent)
        Runtime.getRuntime().exit(0)
    }
}
