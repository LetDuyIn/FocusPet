package com.midterm.petfocus.ui.tasks

import androidx.core.content.ContextCompat
import com.midterm.petfocus.R
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.midterm.petfocus.data.Repeat
import com.midterm.petfocus.data.Task
import com.midterm.petfocus.databinding.ItemTaskBinding
import com.midterm.petfocus.logic.GameRules
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TaskAdapter(
    /** Trả về cả view của checkbox để hiện hiệu ứng "+xu" ngay tại đó. */
    private val onComplete: (Task, android.view.View) -> Unit,
    private val onUncheck: (Task) -> Unit,
    private val onEdit: (Task) -> Unit,
    private val onDelete: (Task) -> Unit
) : ListAdapter<Task, TaskAdapter.VH>(Diff) {

    private val dateFormat = SimpleDateFormat("dd/MM", Locale.getDefault())

    inner class VH(val b: ItemTaskBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(ItemTaskBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val task = getItem(position)
        val b = holder.b
        val now = System.currentTimeMillis()

        val ctx = b.root.context
        b.tvTaskTitle.text = task.title
        b.tvTaskTitle.struck = task.isDone
        b.tvTaskTitle.setTextColor(ContextCompat.getColor(ctx, if (task.isDone) R.color.text_secondary else R.color.text_primary))

        // Lề sổ: ô vuông vẽ tay, làm xong thì đóng dấu chân mèo hơi nghiêng (mỗi việc nghiêng một kiểu)
        b.ivCheck.setImageResource(if (task.isDone) R.drawable.art_paw else R.drawable.check_box_empty)
        b.ivCheck.rotation = if (task.isDone) ((task.id * 37) % 31 - 15).toFloat() else 0f
        b.ivCheck.setOnClickListener { v -> if (task.isDone) onUncheck(task) else onComplete(task, v) }

        val overdue = GameRules.isOverdue(task, now)
        val due = task.dueDate?.let { dateFormat.format(Date(it)) }
        val paws = "🐾".repeat(task.difficulty.ordinal + 1)
        b.tvRewardBadge.text = when {
            task.isDone -> "+${task.coinsEarned}🪙"
            overdue -> "trễ $due · ${task.difficulty.coins / 2}🪙"
            else -> buildString {
                if (task.repeat != Repeat.NONE) append("🔁 ")
                if (due != null) append("$due · ")
                append("$paws ${task.difficulty.coins}🪙")
            }
        }
        b.tvRewardBadge.setTextColor(ContextCompat.getColor(ctx, if (overdue) R.color.danger_text else R.color.text_secondary))
        b.root.contentDescription = "${task.title}, ${task.difficulty.label}" + if (task.isDone) ", đã xong" else ""

        b.root.setOnClickListener { if (!task.isDone) onEdit(task) }
        b.btnDeleteTask.setOnClickListener { onDelete(task) }
    }

    private object Diff : DiffUtil.ItemCallback<Task>() {
        override fun areItemsTheSame(a: Task, b: Task) = a.id == b.id
        override fun areContentsTheSame(a: Task, b: Task) = a == b
    }
}
