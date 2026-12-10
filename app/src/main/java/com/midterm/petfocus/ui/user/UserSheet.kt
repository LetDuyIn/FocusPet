package com.midterm.petfocus.ui.user

import android.app.Dialog
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.util.Patterns
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.midterm.petfocus.FocusPetApp
import com.midterm.petfocus.R
import com.midterm.petfocus.data.User
import com.midterm.petfocus.ui.art.ArtButton
import com.midterm.petfocus.ui.art.ArtIcons
import com.midterm.petfocus.ui.art.ArtTextView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class UserSheet(private val required: Boolean = false) : DialogFragment() {

    private val repo get() = (requireActivity().application as FocusPetApp).repository

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        isCancelable = !required
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * dp).toInt(), pad, (8 * dp).toInt())
        }
        val listContainer = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        root.addView(listContainer)

        val btnLoginOnline = ArtButton(
            ctx,
            null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            text = "☁️ Đăng nhập tài khoản Online"
            setOnClickListener { showOnlineLoginDialog() }
        }
        root.addView(btnLoginOnline)

        val btnNew = ArtButton(ctx).apply {
            text = "+ Đăng ký tài khoản Online"
            setOnClickListener { showCreateDialog() }
        }
        root.addView(btnNew)

        val builder = MaterialAlertDialogBuilder(ctx)
            .setTitle(ArtIcons.art(ctx, if (required) "Đăng nhập FocusPet 🐾" else "Quản lý tài khoản 🐾"))
            .setView(root)

        if (!required) {
            builder.setNeutralButton("Đăng xuất") { _, _ -> repo.logout() }
            builder.setNegativeButton("Đóng", null)
        }

        lifecycleScope.launch {
            val users = repo.users.first()
            val activeId = repo.currentUserId.value
            listContainer.removeAllViews()
            if (users.isEmpty()) {
                listContainer.addView(ArtTextView(ctx).apply {
                    text = "Chưa có tài khoản trên máy. Hãy đăng nhập hoặc đăng ký tài khoản Online để đồng bộ thú cưng!"
                    setPadding(0, 0, 0, (12 * dp).toInt())
                })
            } else {
                users.forEach { user ->
                    listContainer.addView(buildUserRow(user, user.id == activeId))
                }
            }
        }
        return builder.create()
    }

    private fun buildUserRow(user: User, isActive: Boolean): LinearLayout {
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        val badge = if (user.firebaseUid != null) "☁️ " else ""
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (4 * dp).toInt(), 0, (4 * dp).toInt())

            val btnSelect = ArtButton(
                ctx,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
            ).apply {
                text = if (isActive) "✔ $badge${user.username} (Đang dùng)" else "$badge${user.username}"
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    if (isActive) {
                        dismiss()
                    } else if (user.password.isEmpty()) {
                        repo.switchUser(user.id)
                        dismiss()
                    } else {
                        showPasswordDialog(user)
                    }
                }
            }
            addView(btnSelect)

            if (!isActive) {
                val btnDel = ArtButton(ctx, null, android.R.attr.borderlessButtonStyle).apply {
                    text = "Xóa"
                    setTextColor(ContextCompat.getColor(ctx, R.color.danger_text))
                    setOnClickListener {
                        MaterialAlertDialogBuilder(ctx)
                            .setTitle("Xóa tài khoản “${user.username}” khỏi máy?")
                            .setMessage("Dữ liệu trên thiết bị này sẽ bị xóa (tài khoản Online vẫn được lưu trên đám mây).")
                            .setNegativeButton("Hủy", null)
                            .setPositiveButton("Xóa") { _, _ ->
                                lifecycleScope.launch { repo.deleteUser(user.id); dismiss() }
                            }
                            .show()
                    }
                }
                addView(btnDel)
            }
        }
    }

    /**
     * Tạo cặp TextInputLayout + TextInputEditText có viền bo, báo lỗi đỏ và icon con mắt (nếu là mật khẩu)
     */
    private fun createInputField(
        hintText: String,
        inputTypeFlags: Int,
        isPassword: Boolean = false,
        showClearButton: Boolean = false,
        maxLength: Int? = null
    ): Pair<TextInputLayout, TextInputEditText> {
        val ctx = requireContext()
        val dp = resources.displayMetrics.density

        val til = TextInputLayout(ctx).apply {
            hint = hintText
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            isErrorEnabled = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (6 * dp).toInt()
            }
        }

        val et = TextInputEditText(til.context).apply {
            inputType = inputTypeFlags
            maxLines = 1
            if (maxLength != null) {
                filters = arrayOf(InputFilter.LengthFilter(maxLength))
            }
            doAfterTextChanged { til.error = null }
        }

        til.addView(et)

        // Gắn icon sau khi addView(et) để Material tự kích hoạt nút con mắt ẩn/hiện mật khẩu
        when {
            isPassword -> til.endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
            showClearButton -> til.endIconMode = TextInputLayout.END_ICON_CLEAR_TEXT
        }

        return Pair(til, et)
    }

    private fun showPasswordDialog(user: User) {
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()

        val (tilPass, etPass) = createInputField(
            hintText = "Nhập mật khẩu",
            inputTypeFlags = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            isPassword = true
        )

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (8 * dp).toInt(), pad, 0)
            addView(tilPass)
        }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle("Đăng nhập: ${user.username}")
            .setView(box)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Đăng nhập", null)
            .create()

        dialog.setOnShowListener {
            val btnOk = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            btnOk.setOnClickListener {
                val pass = etPass.text?.toString().orEmpty()
                if (pass.isEmpty()) {
                    tilPass.error = "Vui lòng nhập mật khẩu."
                    return@setOnClickListener
                }

                btnOk.isEnabled = false
                btnOk.text = "Đang tải..."
                lifecycleScope.launch {
                    val ok = repo.login(user.id, pass)
                    if (!isAdded) return@launch
                    if (ok) {
                        dialog.dismiss()
                        dismiss()
                    } else {
                        btnOk.isEnabled = true
                        btnOk.text = "Đăng nhập"
                        tilPass.error = "Sai mật khẩu hoặc lỗi kết nối!"
                    }
                }
            }
        }
        dialog.show()
    }

    private fun showOnlineLoginDialog() {
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()

        val (tilEmail, etEmail) = createInputField(
            hintText = "Email đã đăng ký (vd: nguyen@gmail.com)",
            inputTypeFlags = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            showClearButton = true
        )
        val (tilPass, etPass) = createInputField(
            hintText = "Mật khẩu",
            inputTypeFlags = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            isPassword = true
        )

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (8 * dp).toInt(), pad, 0)
            addView(tilEmail)
            addView(tilPass)
        }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle("Đăng nhập Online ☁️")
            .setView(box)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Đăng nhập", null)
            .create()

        dialog.setOnShowListener {
            val btnOk = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            btnOk.setOnClickListener {
                val email = etEmail.text?.toString()?.trim().orEmpty()
                val pass = etPass.text?.toString().orEmpty()

                var valid = true
                if (email.isEmpty()) {
                    tilEmail.error = "Vui lòng nhập email."
                    valid = false
                } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                    tilEmail.error = "Email không đúng định dạng."
                    valid = false
                }
                if (pass.isEmpty()) {
                    tilPass.error = "Vui lòng nhập mật khẩu."
                    valid = false
                }
                if (!valid) return@setOnClickListener

                btnOk.isEnabled = false
                btnOk.text = "Đang đồng bộ..."
                lifecycleScope.launch {
                    repo.loginOnline(email, pass)
                        .onSuccess {
                            if (!isAdded) return@onSuccess
                            Toast.makeText(ctx, "Đã tải dữ liệu tài khoản ${it.username}!", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                            dismiss()
                        }
                        .onFailure {
                            if (!isAdded) return@onFailure
                            btnOk.isEnabled = true
                            btnOk.text = "Đăng nhập"
                            Toast.makeText(ctx, it.message, Toast.LENGTH_SHORT).show()
                        }
                }
            }
        }
        dialog.show()
    }

    private fun showCreateDialog() {
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()

        val (tilEmail, etEmail) = createInputField(
            hintText = "Email (vd: nguyen@gmail.com)",
            inputTypeFlags = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            showClearButton = true
        )
        val (tilPass, etPass) = createInputField(
            hintText = "Mật khẩu (tối thiểu 6 ký tự)",
            inputTypeFlags = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            isPassword = true
        )
        val (tilConfirmPass, etConfirmPass) = createInputField(
            hintText = "Xác nhận lại mật khẩu",
            inputTypeFlags = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            isPassword = true
        )
        val (tilPet, etPet) = createInputField(
            hintText = "Tên thú cưng (mặc định: Mimi)",
            inputTypeFlags = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS,
            maxLength = 20
        )

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (8 * dp).toInt(), pad, 0)
            addView(tilEmail)
            addView(tilPass)
            addView(tilConfirmPass)
            addView(tilPet)
        }

        val scrollView = ScrollView(ctx).apply {
            addView(box)
        }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle("Đăng ký tài khoản Online ☁️")
            .setView(scrollView)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Đăng ký", null)
            .create()

        dialog.setOnShowListener {
            val btnOk = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            btnOk.setOnClickListener {
                val email = etEmail.text?.toString()?.trim().orEmpty()
                val pass = etPass.text?.toString().orEmpty()
                val confirmPass = etConfirmPass.text?.toString().orEmpty()
                val petName = etPet.text?.toString()?.trim().orEmpty()

                var valid = true
                if (email.isEmpty()) {
                    tilEmail.error = "Vui lòng nhập email."
                    valid = false
                } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                    tilEmail.error = "Email không đúng định dạng."
                    valid = false
                }

                if (pass.isBlank()) {
                    tilPass.error = "Vui lòng nhập mật khẩu."
                    valid = false
                } else if (pass.length < 6) {
                    tilPass.error = "Mật khẩu phải có ít nhất 6 ký tự."
                    valid = false
                }

                if (confirmPass.isEmpty()) {
                    tilConfirmPass.error = "Vui lòng nhập lại mật khẩu."
                    valid = false
                } else if (pass != confirmPass) {
                    tilConfirmPass.error = "Mật khẩu xác nhận không khớp."
                    valid = false
                }

                if (!valid) return@setOnClickListener

                btnOk.isEnabled = false
                btnOk.text = "Đang tạo..."
                lifecycleScope.launch {
                    repo.registerOnline(email, pass, petName)
                        .onSuccess {
                            if (!isAdded) return@onSuccess
                            Toast.makeText(ctx, "Tạo tài khoản Online thành công!", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                            dismiss()
                        }
                        .onFailure {
                            if (!isAdded) return@onFailure
                            btnOk.isEnabled = true
                            btnOk.text = "Đăng ký"
                            Toast.makeText(ctx, it.message, Toast.LENGTH_SHORT).show()
                        }
                }
            }
        }
        dialog.show()
    }

    companion object { const val TAG = "user_sheet" }
}