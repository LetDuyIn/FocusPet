package com.midterm.petfocus

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.midterm.petfocus.logic.GameRules
import com.midterm.petfocus.logic.Quests
import com.midterm.petfocus.reminder.Reminders
import com.midterm.petfocus.ui.art.ArtIcons
import com.midterm.petfocus.ui.focus.FocusMode
import com.midterm.petfocus.ui.focus.FocusResult
import com.midterm.petfocus.ui.focus.FocusViewModel
import com.midterm.petfocus.ui.pet.PetViewModel
import com.midterm.petfocus.ui.user.UserSheet
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val focusVm: FocusViewModel by viewModels()
    // Tạo sớm để chỉ số pet được cập nhật ngay khi mở app
    private val petVm: PetViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Android mới vẽ app tràn lên cả thanh trạng thái: đẩy nội dung xuống dưới để không bị đè
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.nav_host_fragment)) { v, insets ->
            v.updatePadding(top = insets.getInsets(WindowInsetsCompat.Type.systemBars()).top)
            insets
        }

        // Mặc định mở màn hình Thú cưng đầu tiên
        if (savedInstanceState == null) {
            loadFragment(PetFragment())
        }

        val bottomNav = findViewById<BottomNavigationView>(R.id.bottom_nav)
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_pet -> {
                    loadFragment(PetFragment())
                    true
                }
                R.id.nav_tasks -> {
                    loadFragment(TasksFragment())
                    true
                }
                R.id.nav_focus -> {
                    loadFragment(FocusFragment())
                    true
                }
                R.id.nav_stats -> {
                    loadFragment(StatsFragment())
                    true
                }
                else -> false
            }
        }
        // Bấm lại tab đang mở thì không tạo lại màn hình
        bottomNav.setOnItemReselectedListener { }

        // Đang tập trung mà bấm Back thì hỏi lại, tránh thoát app làm thất bại phiên
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                MaterialAlertDialogBuilder(this@MainActivity)
                    .setTitle("Đang tập trung")
                    .setMessage("Thoát app bây giờ sẽ làm phiên tập trung thất bại. Bạn có muốn bỏ cuộc?")
                    .setNegativeButton("Ở lại", null)
                    .setPositiveButton("Bỏ cuộc") { _, _ -> focusVm.giveUp() }
                    .show()
            }
        }.also { cb ->
            // Giờ nghỉ thì cho thoát bình thường
            lifecycleScope.launch {
                focusVm.state.collect { cb.isEnabled = it.running && it.mode == FocusMode.FOCUS }
            }
        })

        // Kiểm tra đăng nhập / khôi phục tài khoản cũ, sau đó điểm danh & xin quyền thông báo
        lifecycleScope.launch {
            val repo = (application as FocusPetApp).repository
            repo.restoreLegacyUserIfNeeded()
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                repo.currentUserId.collect { uid ->
                    if (uid <= 0L && supportFragmentManager.findFragmentByTag(UserSheet.TAG) == null) {
                        UserSheet(required = true).show(supportFragmentManager, UserSheet.TAG)
                    } else if (uid > 0L) {
                        checkInIfNeeded()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Reminders.canNotify(this@MainActivity)) {
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }
            }
        }

        // Hiện kết quả phiên tập trung dù đang ở tab nào
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                focusVm.result.collect { result -> result?.let(::showFocusResult) }
            }
        }
    }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                Toast.makeText(this, "Bạn có thể bật thông báo sau trong Cài đặt.", Toast.LENGTH_SHORT).show()
            }
        }

    private fun showFocusResult(result: FocusResult) {
        focusVm.consumeResult()
        if (result !is FocusResult.Failed) vibrateIfEnabled()
        val dialog = MaterialAlertDialogBuilder(this)
        when (result) {
            is FocusResult.Completed -> {
                val r = result.reward
                var msg = "Bạn đã tập trung ${result.minutes} phút.\n+${r.coins} 🪙 • +${r.exp} EXP ⭐"
                if (r.levelsGained > 0) msg += "\n🎉 Thú cưng đã lên cấp!"
                val longBreak = result.longBreak
                msg += if (longBreak) "\n\nĐã xong 4 phiên, nghỉ dài ${result.breakMinutes} phút nhé!"
                else "\n\nNghỉ ngắn ${result.breakMinutes} phút rồi học tiếp?"
                dialog.setTitle(ArtIcons.art(this, "Tuyệt vời! 🎉"))
                    .setMessage(ArtIcons.art(this, msg))
                    .setPositiveButton("Nghỉ ${result.breakMinutes} phút") { _, _ -> focusVm.startBreak(result.breakMinutes) }
                    .setNegativeButton("Để sau", null)
            }
            is FocusResult.Failed -> dialog.setTitle("Phiên tập trung thất bại")
                .setMessage(ArtIcons.art(this, result.reason))
                .setPositiveButton("OK", null)
            FocusResult.BreakDone -> dialog.setTitle(ArtIcons.art(this, "Hết giờ nghỉ 🌿"))
                .setMessage(ArtIcons.art(this, "Mèo đã nạp lại năng lượng ⚡ Sẵn sàng phiên tiếp theo chưa?"))
                .setPositiveButton("Bắt đầu phiên mới") { _, _ -> focusVm.start() }
                .setNegativeButton("Để sau", null)
        }
        dialog.show()
        petVm.refresh()
    }

    /** Rung nhẹ khi hết phiên hoặc hết giờ nghỉ (tắt được trong Cài đặt). */
    private fun vibrateIfEnabled() {
        if (!(application as FocusPetApp).settings.vibrateOnFinish) return
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION") getSystemService(android.os.Vibrator::class.java)
        }
        vibrator?.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 180, 120, 260), -1))
    }

    override fun onStart() {
        super.onStart()
        focusVm.onAppShown()
        lifecycleScope.launch {
            (application as FocusPetApp).repository.syncFromCloud()
        }
    }

    /** Điểm danh mỗi ngày một lần khi mở app; điểmdanh liên tiếp thì thưởng tăng dần. */
    private fun checkInIfNeeded() {
        lifecycleScope.launch {
            val (streak, coins) = (application as FocusPetApp).repository.checkIn() ?: return@launch
            val next = Quests.checkInReward(streak + 1)
            val tomorrow = if (next > coins) "Mai quay lại để nhận $next 🪙 nhé!" else "Bạn đang nhận mức thưởng cao nhất!"
            MaterialAlertDialogBuilder(this@MainActivity)
                .setTitle(ArtIcons.art(this@MainActivity, "Điểm danh ngày $streak 🔥"))
                .setMessage(ArtIcons.art(this@MainActivity, "+$coins 🪙 cho ngày điểm danh liên tiếp thứ $streak.\n$tomorrow"))
                .setPositiveButton("Nhận", null)
                .show()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            val screenOn = getSystemService(PowerManager::class.java).isInteractive
            focusVm.onAppHidden(screenOn)
        }
    }

    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.nav_host_fragment, fragment)
            .commit()
    }
}