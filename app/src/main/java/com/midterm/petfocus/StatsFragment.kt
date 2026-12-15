package com.midterm.petfocus

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.snackbar.Snackbar
import com.midterm.petfocus.databinding.FragmentStatsBinding
import com.midterm.petfocus.databinding.ItemBadgeBinding
import com.midterm.petfocus.databinding.ItemQuestBinding
import com.midterm.petfocus.logic.QuestProgress
import com.midterm.petfocus.logic.Quests
import com.midterm.petfocus.logic.Badge
import com.midterm.petfocus.logic.StatsSnapshot
import com.midterm.petfocus.ui.RewardFx
import com.midterm.petfocus.ui.art.ArtIcons
import com.midterm.petfocus.ui.art.Ink
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class StatsFragment : Fragment(R.layout.fragment_stats) {

    private val repo get() = (requireActivity().application as FocusPetApp).repository

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentStatsBinding.bind(view)

        b.btnAllDone.setOnClickListener { btn ->
            btn.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                repo.claimAllDoneBonus()?.let {
                    RewardFx.floatText(btn, "+${it.coins} 🪙")
                    Snackbar.make(b.root, ArtIcons.art(requireContext(), "Mở rương: +${it.coins} 🪙")!!, Snackbar.LENGTH_SHORT).show()
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(repo.stats, repo.claimedBadges) { s, claimed -> s to claimed }
                        .collect { (s, claimed) -> render(b, s, claimed) }
                }
                // Ngày được chốt khi màn hình mở lại (repeatOnLifecycle), nên qua ngày mới sẽ đổi nhiệm vụ
                launch {
                    combine(repo.dailyQuests(), repo.allDoneClaimedToday()) { q, bonus -> q to bonus }
                        .collect { (quests, bonusClaimed) -> renderQuests(b, quests, bonusClaimed) }
                }
            }
        }
    }

    private fun renderQuests(b: FragmentStatsBinding, quests: List<QuestProgress>, bonusClaimed: Boolean) {
        val claimedCount = quests.count { it.claimed }
        b.tvQuestsTitle.text = "Việc nhỏ hôm nay · $claimedCount/${quests.size}"
        b.layoutQuests.removeAllViews()
        quests.forEach { qp ->
            val q = qp.quest
            val item = ItemQuestBinding.inflate(LayoutInflater.from(requireContext()), b.layoutQuests, false)
            item.tvIcon.text = q.emoji
            item.tvTitle.text = q.title
            item.progress.max = q.target
            item.progress.progress = qp.progress
            item.tvProgress.text = when {
                qp.claimed -> "Đã nhận +${q.rewardCoins} 🪙"
                else -> "${qp.progress}/${q.target} · thưởng ${q.rewardCoins} 🪙 và ${Quests.QUEST_EXP} EXP"
            }
            // Chỉ hiện nút khi đã làm đủ và chưa nhận
            item.btnClaim.isVisible = qp.done && !qp.claimed
            item.btnClaim.text = "Nhận"
            item.btnClaim.setOnClickListener { btn ->
                btn.isEnabled = false
                viewLifecycleOwner.lifecycleScope.launch {
                    repo.claimQuest(q)?.let { RewardFx.floatText(btn, "+${it.coins} 🪙") }
                }
            }
            item.root.alpha = if (qp.claimed) 0.6f else 1f
            b.layoutQuests.addView(item.root)
        }
        val allClaimed = claimedCount == quests.size
        b.btnAllDone.text = when {
            bonusClaimed -> "Đã mở rương hôm nay"
            allClaimed -> "Mở rương: +${Quests.ALL_DONE_BONUS} 🪙"
            else -> "🔒 Xong cả 3 việc để mở rương +${Quests.ALL_DONE_BONUS} 🪙"
        }
        b.btnAllDone.isEnabled = allClaimed && !bonusClaimed
    }

    private fun render(b: FragmentStatsBinding, s: StatsSnapshot, claimed: Set<String>) {
        b.tvStreakBig.text = "${s.streak}"
        b.tvStatsSubtitle.text = when {
            s.streak == 0 -> "Làm một việc hôm nay để bắt đầu chuỗi"
            else -> "kỷ lục ${s.bestStreak} · " + SimpleDateFormat("'tháng' M", Locale.forLanguageTag("vi")).format(Date())
        }
        b.calendarPaws.activeDays = s.activeDays

        val rate = if (s.focusSessions + s.failedSessions == 0) 0
        else s.focusSessions * 100 / (s.focusSessions + s.failedSessions)
        b.tvTotals.text = "📚 ${formatMinutes(s.totalFocusMinutes)} tập trung   ✅ ${s.tasksDone} việc xong   ⏱️ ${s.focusSessions} phiên ($rate%)"

        b.chartFocus.days = s.last7Days

        val unlocked = Badge.entries.count { it.unlocked(s) }
        b.tvBadgesTitle.text = "Bộ tem · $unlocked/${Badge.entries.size}"
        b.layoutBadges.removeAllViews()
        val ctx = requireContext()
        val tiles = listOf(R.color.tile_peach, R.color.tile_mint, R.color.tile_lilac, R.color.tile_sky)
        // Thứ tự: chờ nhận thưởng → đã nhận → chưa mở khóa
        Badge.entries.sortedBy {
            when {
                it.unlocked(s) && it.name !in claimed -> 0
                it.unlocked(s) -> 1
                else -> 2
            }
        }.forEachIndexed { i, badge ->
            val item = ItemBadgeBinding.inflate(LayoutInflater.from(ctx), b.layoutBadges, false)
            val ok = badge.unlocked(s)
            val isClaimed = badge.name in claimed
            item.tvEmoji.text = if (ok) badge.emoji else "🔒"
            item.tvTitle.text = badge.title
            item.tvTitle.setTextColor(Ink.color(ctx, if (ok) R.color.text_primary else R.color.text_secondary))
            // Tem đã có: tô màu, dán nghiêng; chưa có: khung nét đứt trống
            item.stamp.background = if (ok) {
                Ink.box(ctx, Ink.color(ctx, tiles[badge.ordinal % tiles.size]), radiusDp = 4f, shadowDp = 0f, dashed = true)
            } else {
                Ink.box(ctx, android.graphics.Color.TRANSPARENT, radiusDp = 4f, shadowDp = 0f, dashed = true,
                    stroke = Ink.color(ctx, R.color.stamp_empty))
            }
            item.stamp.rotation = if (ok) ((badge.ordinal * 7) % 11 - 5).toFloat() else 0f
            item.stamp.setOnClickListener {
                Snackbar.make(b.root, ArtIcons.art(ctx, "${badge.title}: ${badge.description} · thưởng ${badge.rewardCoins} 🪙")!!, Snackbar.LENGTH_SHORT).show()
            }
            item.tvState.text = if (isClaimed) "đã nhận ${badge.rewardCoins} 🪙" else ""
            item.tvState.isVisible = isClaimed
            item.btnClaim.isVisible = ok && !isClaimed
            item.btnClaim.text = "Nhận ${badge.rewardCoins} 🪙"
            item.btnClaim.setOnClickListener { btn -> claim(b, badge, s, btn) }
            b.layoutBadges.addView(item.root)
        }
    }

    private fun claim(b: FragmentStatsBinding, badge: Badge, s: StatsSnapshot, anchor: View) {
        anchor.isEnabled = false
        RewardFx.floatText(anchor, "+${badge.rewardCoins} 🪙")
        viewLifecycleOwner.lifecycleScope.launch {
            val reward = repo.claimBadge(badge, s)
            if (reward != null) {
                Snackbar.make(b.root, ArtIcons.art(requireContext(), "${badge.emoji} Đã nhận ${reward.coins} 🪙 từ tem “${badge.title}”")!!, Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    private fun formatMinutes(min: Int) = if (min < 60) "${min}p" else "${min / 60}h${"%02d".format(min % 60)}"
}
