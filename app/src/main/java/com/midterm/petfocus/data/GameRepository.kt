package com.midterm.petfocus.data

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.midterm.petfocus.logic.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest

sealed class ActionResult {
    data class Success(val message: String, val levelsGained: Int) : ActionResult()
    data class Failure(val reason: String) : ActionResult()
}

/**
 * Nơi duy nhất ghi dữ liệu. Mọi thay đổi xu/EXP/chỉ số đều chạy trong transaction,
 * luôn trừ chỉ số theo thời gian (decay) trước khi cộng/trừ và đồng bộ ngầm lên Cloud Firestore.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GameRepository(
    private val db: AppDatabase,
    context: Context,
    private val ownerName: () -> String = { AppSettings(context).ownerName }
) {
    private val userDao = db.userDao()
    private val petDao = db.petDao()
    private val taskDao = db.taskDao()
    private val focusDao = db.focusDao()
    private val ownedDao = db.ownedItemDao()
    private val badgeDao = db.badgeDao()
    private val dailyDao = db.dailyDao()

    private val firebaseSync = FirebaseSyncManager()
    private val cloudScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var lastLocalWriteAt = 0L
    private var pushJob: Job? = null

    private val prefs = context.applicationContext.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val _currentUserId = MutableStateFlow(prefs.getLong("current_user_id", -1L))
    val currentUserId: StateFlow<Long> = _currentUserId.asStateFlow()

    val users: Flow<List<User>> = userDao.observeAll()
    val currentUser: Flow<User?> = combine(currentUserId, users) { uid, list ->
        list.firstOrNull { it.id == uid }
    }

    private fun uid(): Long = _currentUserId.value
    private fun now() = System.currentTimeMillis()
    private fun today() = GameRules.startOfDay(now())

    // ---------- Đồng bộ ngầm lên Cloud Firestore ----------
    private fun scheduleCloudSync(targetUserId: Long = uid()) {
        if (targetUserId <= 0L) return
        lastLocalWriteAt = now()
        pushJob?.cancel()
        pushJob = cloudScope.launch {
            delay(300L)
            runCatching {
                val user = userDao.get(targetUserId) ?: return@launch
                val fUid = user.firebaseUid ?: return@launch
                firebaseSync.pushAllData(
                    firebaseUid = fUid,
                    email = user.username,
                    pet = petDao.get(targetUserId),
                    tasks = taskDao.getAll(targetUserId),
                    ownedItems = ownedDao.getAll(targetUserId),
                    focusSessions = focusDao.getAll(targetUserId),
                    badgeClaims = badgeDao.getAll(targetUserId),
                    dailyClaims = dailyDao.getAll(targetUserId)
                )
            }.onFailure { e ->
                Log.e("FirebaseSync", "Push failed", e)
            }
        }
    }

    /** Kéo dữ liệu mới nhất từ Cloud Firestore về Room cho tài khoản online hiện tại. */
    suspend fun syncFromCloud(): Boolean {
        val u = uid()
        if (u <= 0L) return false
        val user = userDao.get(u) ?: return false
        val fUid = user.firebaseUid ?: return false

        val pullStartedAt = now()
        val cloudData = runCatching { firebaseSync.pullAllData(fUid, u) }
            .onFailure { e -> Log.e("FirebaseSync", "Sync pull failed", e) }
            .getOrNull() ?: return false

        if (lastLocalWriteAt > pullStartedAt) return false

        db.withTransaction {
            if (cloudData.pet != null) {
                petDao.upsert(cloudData.pet)
            }
            taskDao.deleteAllForUser(u)
            cloudData.tasks.forEach { taskDao.insert(it) }

            ownedDao.deleteAllForUser(u)
            cloudData.ownedItems.forEach { ownedDao.insert(it) }

            focusDao.deleteAllForUser(u)
            cloudData.focusSessions.forEach { focusDao.insert(it) }

            cloudData.badgeClaims.forEach { badgeDao.insert(it) }
            cloudData.dailyClaims.forEach { dailyDao.insert(it) }
        }
        return true
    }

    // ---------- Quản lý tài khoản (Online Firebase + Offline Room) ----------
    suspend fun restoreLegacyUserIfNeeded() {
        if (!prefs.contains("current_user_id")) {
            userDao.getFirst()?.let { switchUser(it.id) }
        }
    }

    private fun hashPassword(raw: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray())
            .joinToString("") { "%02x".format(it) }

    /** Đăng ký tài khoản online qua Firebase Auth và khởi tạo dữ liệu trên Firestore + Room. */
    suspend fun registerOnline(email: String, password: String, petName: String): Result<User> = runCatching {
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty()) throw IllegalArgumentException("Hãy nhập email")
        if (password.length < 6) throw IllegalArgumentException("Mật khẩu phải từ 6 ký tự trở lên")

        val fUid = firebaseSync.register(cleanEmail, password)
        val cleanPet = petName.trim().ifBlank { "Mimi" }.take(20)

        val createdUser = db.withTransaction {
            val existing = userDao.findByFirebaseUid(fUid) ?: userDao.findByName(cleanEmail)
            val localId = if (existing != null) {
                userDao.update(existing.copy(username = cleanEmail, firebaseUid = fUid))
                existing.id
            } else {
                userDao.insert(
                    User(
                        username = cleanEmail,
                        password = "FIREBASE_AUTH",
                        firebaseUid = fUid
                    )
                )
            }
            petDao.upsert(PetState(userId = localId, name = cleanPet, lastUpdated = now()))
            switchUser(localId)
            User(id = localId, username = cleanEmail, password = "FIREBASE_AUTH", firebaseUid = fUid)
        }

        scheduleCloudSync(createdUser.id)
        createdUser
    }

    /** Đăng nhập online qua Firebase Auth và khôi phục toàn bộ dữ liệu từ Firestore về máy. */
    suspend fun loginOnline(email: String, password: String): Result<User> = runCatching {
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty()) throw IllegalArgumentException("Hãy nhập email")
        if (password.isBlank()) throw IllegalArgumentException("Hãy nhập mật khẩu")

        val fUid = firebaseSync.login(cleanEmail, password)

        val localUser = db.withTransaction {
            val existing = userDao.findByFirebaseUid(fUid) ?: userDao.findByName(cleanEmail)
            if (existing != null) {
                val updated = existing.copy(username = cleanEmail, firebaseUid = fUid)
                userDao.update(updated)
                updated
            } else {
                val newId = userDao.insert(
                    User(
                        username = cleanEmail,
                        password = "FIREBASE_AUTH",
                        firebaseUid = fUid
                    )
                )
                User(id = newId, username = cleanEmail, password = "FIREBASE_AUTH", firebaseUid = fUid)
            }
        }

        val pullResult = runCatching { firebaseSync.pullAllData(fUid, localUser.id) }
            .onFailure { e -> Log.e("FirebaseSync", "Login pull failed", e) }
        val cloudData = pullResult.getOrNull()

        lastLocalWriteAt = now()
        db.withTransaction {
            if (cloudData != null) {
                if (cloudData.pet != null) {
                    petDao.upsert(cloudData.pet)
                } else if (petDao.get(localUser.id) == null) {
                    petDao.upsert(PetState(userId = localUser.id, lastUpdated = now()))
                }

                taskDao.deleteAllForUser(localUser.id)
                cloudData.tasks.forEach { taskDao.insert(it) }

                ownedDao.deleteAllForUser(localUser.id)
                cloudData.ownedItems.forEach { ownedDao.insert(it) }

                focusDao.deleteAllForUser(localUser.id)
                cloudData.focusSessions.forEach { focusDao.insert(it) }

                cloudData.badgeClaims.forEach { badgeDao.insert(it) }
                cloudData.dailyClaims.forEach { dailyDao.insert(it) }
            } else if (petDao.get(localUser.id) == null) {
                petDao.upsert(PetState(userId = localUser.id, lastUpdated = now()))
            }
            switchUser(localUser.id)
        }

        // Chỉ đẩy dữ liệu khởi tạo lên Cloud nếu kéo thành công nhưng tài khoản trên Cloud chưa có dữ liệu
        if (pullResult.isSuccess && cloudData == null) {
            scheduleCloudSync(localUser.id)
        }
        localUser
    }

    /** Giữ tương thích tạo tài khoản cục bộ nếu cần. */
    suspend fun createUser(username: String, password: String, petName: String): Result<User> = db.withTransaction {
        val cleanUser = username.trim().take(24)
        if (cleanUser.isEmpty()) return@withTransaction Result.failure(IllegalArgumentException("Hãy nhập tên tài khoản"))
        if (password.isBlank()) return@withTransaction Result.failure(IllegalArgumentException("Hãy nhập mật khẩu"))
        if (userDao.findByName(cleanUser) != null) {
            return@withTransaction Result.failure(IllegalArgumentException("Tên tài khoản đã tồn tại"))
        }
        val hashed = hashPassword(password)
        val newId = userDao.insert(User(username = cleanUser, password = hashed))
        val cleanPet = petName.trim().ifBlank { "Mimi" }.take(20)
        petDao.upsert(PetState(userId = newId, name = cleanPet, lastUpdated = now()))
        switchUser(newId)
        Result.success(User(id = newId, username = cleanUser, password = hashed))
    }

    /** Chuyển nhanh giữa các tài khoản đã lưu trên máy và kéo thêm dữ liệu mới nhất từ Cloud. */
    suspend fun login(userId: Long, password: String): Boolean {
        val user = userDao.get(userId) ?: return false
        if (user.firebaseUid != null) {
            if (password.isNotBlank()) {
                return loginOnline(user.username, password).isSuccess
            }
            switchUser(userId)
            syncFromCloud()
            return true
        }
        if (user.password.isNotEmpty() && user.password != hashPassword(password)) return false
        switchUser(userId)
        return true
    }

    fun switchUser(userId: Long) {
        prefs.edit().putLong("current_user_id", userId).apply()
        _currentUserId.value = userId
    }

    fun logout() {
        firebaseSync.logout()
        switchUser(-1L)
    }

    suspend fun deleteUser(userId: Long) = db.withTransaction {
        val user = userDao.get(userId) ?: return@withTransaction
        userDao.delete(user)
        if (_currentUserId.value == userId) logout()
    }

    // ---------- Thú cưng ----------
    val pet: Flow<PetState> = currentUserId.flatMapLatest { uid ->
        if (uid <= 0L) emptyFlow() else petDao.observe(uid).filterNotNull()
    }

    private suspend fun loadPet(userId: Long, now: Long): PetState =
        GameRules.applyDecay(petDao.get(userId) ?: PetState(userId = userId, lastUpdated = now), now)

    suspend fun refreshPet() = db.withTransaction {
        val u = uid(); if (u <= 0L) return@withTransaction
        petDao.upsert(loadPet(u, now()))
    }

    suspend fun renamePet(name: String) {
        db.withTransaction {
            val u = uid(); if (u <= 0L) return@withTransaction
            petDao.upsert(loadPet(u, now()).copy(name = name.trim().take(20)))
        }
        scheduleCloudSync()
    }

    suspend fun doAction(action: PetAction): ActionResult {
        val res = db.withTransaction {
            val u = uid(); if (u <= 0L) return@withTransaction ActionResult.Failure("Chưa đăng nhập.")
            val now = now()
            val pet = loadPet(u, now)
            GameRules.checkAction(pet, action, now)?.let {
                petDao.upsert(pet)
                return@withTransaction ActionResult.Failure(it)
            }
            val acted = GameRules.applyAction(pet, action, now).let { it.copy(coins = it.coins - action.cost) }
            val (leveled, gained) = GameRules.addExp(acted, action.exp)
            petDao.upsert(leveled)
            ActionResult.Success(GameRules.actionMessage(leveled, action, ownerName()), gained)
        }
        if (res is ActionResult.Success) scheduleCloudSync()
        return res
    }

    private suspend fun grant(userId: Long, coins: Int, exp: Int, happinessDelta: Float = 0f): Reward {
        val pet = loadPet(userId, now())
        val actualExp = GameRules.applyExpMultiplier(pet, exp)
        val withCoins = pet.copy(
            coins = (pet.coins + coins).coerceAtLeast(0),
            happiness = (pet.happiness + happinessDelta).coerceIn(0f, GameRules.MAX_STAT)
        )
        val (leveled, gained) = GameRules.addExp(withCoins, actualExp)
        petDao.upsert(leveled)
        return Reward(coins, actualExp, gained)
    }

    // ---------- Công việc ----------
    val tasks: Flow<List<Task>> = currentUserId.flatMapLatest { uid ->
        if (uid <= 0L) flowOf(emptyList()) else taskDao.observeAll(uid)
    }

    fun doneToday(): Flow<Int> = currentUserId.flatMapLatest { uid ->
        if (uid <= 0L) flowOf(0) else taskDao.observeDoneSince(uid, today())
    }

    fun taskCoinsToday(): Flow<Int> = currentUserId.flatMapLatest { uid ->
        if (uid <= 0L) flowOf(0) else taskDao.observeCoinsSince(uid, today())
    }

    suspend fun saveTask(task: Task) {
        val u = uid(); if (u <= 0L) return
        val withUser = task.copy(userId = u)
        if (withUser.id == 0L) taskDao.insert(withUser) else taskDao.update(withUser)
        scheduleCloudSync(u)
    }

    suspend fun completeTask(taskId: Long): Reward? {
        val reward = db.withTransaction {
            val task = taskDao.get(taskId) ?: return@withTransaction null
            if (task.isDone) return@withTransaction null
            val now = now()
            val (coins, exp) = GameRules.taskReward(task, now)
            val r = grant(task.userId, coins, exp, happinessDelta = 3f)
            taskDao.update(task.copy(isDone = true, completedAt = now, coinsEarned = r.coins, expEarned = r.exp))
            GameRules.nextDueDate(task, now)?.let { nextDue ->
                taskDao.insert(
                    task.copy(
                        id = 0, dueDate = nextDue, isDone = false, completedAt = null,
                        coinsEarned = 0, expEarned = 0, createdAt = now, parentId = task.id
                    )
                )
            }
            r
        }
        if (reward != null) scheduleCloudSync()
        return reward
    }

    suspend fun uncompleteTask(taskId: Long): Reward? {
        val reward = db.withTransaction {
            val task = taskDao.get(taskId) ?: return@withTransaction null
            if (!task.isDone) return@withTransaction null
            val pet = GameRules.removeExp(loadPet(task.userId, now()), task.expEarned)
            petDao.upsert(pet.copy(coins = (pet.coins - task.coinsEarned).coerceAtLeast(0)))
            taskDao.update(task.copy(isDone = false, completedAt = null, coinsEarned = 0, expEarned = 0))
            taskDao.deletePendingChildren(task.id)
            Reward(task.coinsEarned, task.expEarned)
        }
        if (reward != null) scheduleCloudSync()
        return reward
    }

    suspend fun deleteTask(task: Task) {
        taskDao.delete(task)
        scheduleCloudSync(task.userId)
    }

    suspend fun restoreTask(task: Task) {
        taskDao.insert(task)
        scheduleCloudSync(task.userId)
    }

    // ---------- Cửa hàng ----------
    val ownedItems: Flow<List<OwnedItem>> = currentUserId.flatMapLatest { uid ->
        if (uid <= 0L) flowOf(emptyList()) else ownedDao.observeAll(uid)
    }

    suspend fun buy(itemId: String): ActionResult {
        val res = db.withTransaction {
            val u = uid(); if (u <= 0L) return@withTransaction ActionResult.Failure("Chưa đăng nhập.")
            val item = ShopCatalog.find(itemId) ?: return@withTransaction ActionResult.Failure("Không tìm thấy món này.")
            val pet = loadPet(u, now())
            val reason = when {
                pet.level < item.minLevel -> "Cần đạt Level ${item.minLevel} để mua ${item.name}."
                item.type == ItemType.BACKGROUND && ownedDao.get(u, item.id) != null -> "Bạn đã có ${item.name} rồi."
                pet.coins < item.price -> "Không đủ xu! Cần ${item.price} xu."
                else -> null
            }
            if (reason != null) return@withTransaction ActionResult.Failure(reason)

            val paid = pet.copy(coins = pet.coins - item.price)
            when (item.type) {
                ItemType.FOOD -> {
                    petDao.upsert(ShopCatalog.applyFood(paid, item))
                    ActionResult.Success("${item.emoji} Măm măm! ${pet.name} thích ${item.name} lắm!", 0)
                }
                ItemType.BACKGROUND -> {
                    petDao.upsert(paid)
                    ownedDao.insert(OwnedItem(u, item.id))
                    ownedDao.equipOnly(u, item.id)
                    ActionResult.Success("Đã mua và dùng phông nền ${item.name} ${item.emoji}", 0)
                }
            }
        }
        if (res is ActionResult.Success) scheduleCloudSync()
        return res
    }

    suspend fun equipBackground(itemId: String) {
        db.withTransaction {
            val u = uid(); if (u <= 0L) return@withTransaction
            if (itemId == ShopCatalog.DEFAULT_BACKGROUND && ownedDao.get(u, itemId) == null) {
                ownedDao.insert(OwnedItem(u, itemId))
            }
            if (ownedDao.get(u, itemId) != null) ownedDao.equipOnly(u, itemId)
        }
        scheduleCloudSync()
    }

    // ---------- Thống kê ----------
    val stats: Flow<StatsSnapshot> = currentUserId.flatMapLatest { uid ->
        if (uid <= 0L) emptyFlow() else combine(
            focusDao.observeCompleted(uid),
            taskDao.observeCompletedTimes(uid),
            focusDao.observeFailedCount(uid),
            pet
        ) { sessions, taskTimes, failed, p ->
            StatsCalculator.build(sessions, taskTimes, failed, p.level, now())
        }
    }

    // ---------- Nhiệm vụ hằng ngày & điểm danh ----------
    fun dailyQuests(): Flow<List<QuestProgress>> = currentUserId.flatMapLatest { uid ->
        if (uid <= 0L) flowOf(emptyList()) else {
            val day = today()
            val counts = combine(
                taskDao.observeDoneSince(uid, day), taskDao.observeHardDoneSince(uid, day),
                focusDao.observeMinutesSince(uid, day), focusDao.observeCompletedSince(uid, day)
            ) { done, hard, minutes, sessions -> DayCounts(done, hard, minutes, sessions) }
            combine(counts, dailyDao.observeClaimed(uid, day)) { c, claimed ->
                Quests.forDay(day).map { q -> QuestProgress(q, q.progressOf(c).coerceAtMost(q.target), q.name in claimed) }
            }
        }
    }

    fun allDoneClaimedToday(): Flow<Boolean> = currentUserId.flatMapLatest { uid ->
        if (uid <= 0L) flowOf(false) else dailyDao.observeClaimed(uid, today()).map { Quests.ALL_DONE_ID in it }
    }

    suspend fun claimQuest(quest: Quest): Reward? {
        val reward = db.withTransaction {
            val u = uid(); if (u <= 0L) return@withTransaction null
            val day = today()
            if (quest !in Quests.forDay(day) || dailyDao.isClaimed(u, day, quest.name) > 0) return@withTransaction null
            if (quest.progressOf(countsFor(u, day)) < quest.target) return@withTransaction null
            dailyDao.insert(DailyClaim(u, day, quest.name, quest.rewardCoins, now()))
            grant(u, quest.rewardCoins, Quests.QUEST_EXP)
        }
        if (reward != null) scheduleCloudSync()
        return reward
    }

    suspend fun claimAllDoneBonus(): Reward? {
        val reward = db.withTransaction {
            val u = uid(); if (u <= 0L) return@withTransaction null
            val day = today()
            if (dailyDao.isClaimed(u, day, Quests.ALL_DONE_ID) > 0) return@withTransaction null
            if (Quests.forDay(day).any { dailyDao.isClaimed(u, day, it.name) == 0 }) return@withTransaction null
            dailyDao.insert(DailyClaim(u, day, Quests.ALL_DONE_ID, Quests.ALL_DONE_BONUS, now()))
            grant(u, Quests.ALL_DONE_BONUS, 0, happinessDelta = 10f)
        }
        if (reward != null) scheduleCloudSync()
        return reward
    }

    suspend fun checkIn(): Pair<Int, Int>? {
        val res = db.withTransaction {
            val u = uid(); if (u <= 0L) return@withTransaction null
            val day = today()
            if (dailyDao.isClaimed(u, day, Quests.CHECK_IN_ID) > 0) return@withTransaction null
            val previous = dailyDao.daysClaimed(u, Quests.CHECK_IN_ID).toSet()
            val streak = Quests.consecutiveDaysEnding(previous, GameRules.addDays(day, -1)) + 1
            val coins = Quests.checkInReward(streak)
            dailyDao.insert(DailyClaim(u, day, Quests.CHECK_IN_ID, coins, now()))
            grant(u, coins, 0)
            streak to coins
        }
        if (res != null) scheduleCloudSync()
        return res
    }

    private suspend fun countsFor(userId: Long, day: Long) = DayCounts(
        tasksDone = taskDao.countDoneSince(userId, day),
        hardTasksDone = taskDao.countHardDoneSince(userId, day),
        focusMinutes = focusDao.minutesSince(userId, day),
        focusSessions = focusDao.completedSince(userId, day)
    )

    // ---------- Huy hiệu ----------
    val claimedBadges: Flow<Set<String>> = currentUserId.flatMapLatest { uid ->
        if (uid <= 0L) flowOf(emptySet()) else badgeDao.observeClaimed(uid).map { it.toSet() }
    }

    suspend fun claimBadge(badge: Badge, snapshot: StatsSnapshot): Reward? {
        val reward = db.withTransaction {
            val u = uid(); if (u <= 0L) return@withTransaction null
            if (!badge.unlocked(snapshot) || badgeDao.isClaimed(u, badge.name) > 0) return@withTransaction null
            badgeDao.insert(BadgeClaim(u, badge.name, now()))
            grant(u, badge.rewardCoins, 0, happinessDelta = 5f)
        }
        if (reward != null) scheduleCloudSync()
        return reward
    }

    // ---------- Nhắc nhở, Widget & Đặt lại dữ liệu ----------
    suspend fun currentPetOrNull(): PetState? = db.withTransaction {
        val u = uid(); if (u <= 0L) return@withTransaction null
        loadPet(u, now()).also { petDao.upsert(it) }
    }

    suspend fun currentPet(): PetState =
        currentPetOrNull() ?: PetState(userId = uid().coerceAtLeast(1L), lastUpdated = now())

    suspend fun overdueCount(): Int = uid().let { if (it <= 0L) 0 else taskDao.countOverdue(it, now()) }

    /** Số việc chưa xong có hạn đúng hôm nay. */
    suspend fun dueTodayCount(): Int = uid().let { if (it <= 0L) 0 else taskDao.countDueOn(it, GameRules.startOfDay(now())) }

    suspend fun pendingTaskCount(): Int = uid().let { if (it <= 0L) 0 else taskDao.countPending(it) }

    /** Xóa toàn bộ dữ liệu chơi (pet, việc, phiên, đồ đã mua...) để chơi lại từ đầu. */
    suspend fun resetAll() = withContext(Dispatchers.IO) {
        db.clearAllTables()
        logout()
    }

    // ---------- Tập trung ----------
    fun focusMinutesToday(): Flow<Int> = currentUserId.flatMapLatest { uid ->
        if (uid <= 0L) flowOf(0) else focusDao.observeMinutesSince(uid, today())
    }

    fun focusSessionsToday(): Flow<Int> = currentUserId.flatMapLatest { uid ->
        if (uid <= 0L) flowOf(0) else focusDao.observeCompletedSince(uid, today())
    }

    suspend fun completeFocus(startTime: Long, minutes: Int): Reward {
        val reward = db.withTransaction {
            val u = uid(); if (u <= 0L) return@withTransaction Reward(0, 0)
            val (coins, exp) = GameRules.focusReward(minutes)
            focusDao.insert(
                FocusSession(
                    userId = u, startTime = startTime, endTime = now(), plannedMinutes = minutes,
                    actualMinutes = minutes, status = SessionStatus.COMPLETED,
                    coinsEarned = coins, expEarned = exp
                )
            )
            val pet = loadPet(u, now())
            petDao.upsert(pet.copy(energy = (pet.energy - minutes / 5f).coerceAtLeast(0f)))
            grant(u, coins, exp, happinessDelta = GameRules.FOCUS_SUCCESS_HAPPINESS)
        }
        scheduleCloudSync()
        return reward
    }

    suspend fun finishBreak() {
        db.withTransaction {
            val u = uid(); if (u <= 0L) return@withTransaction
            val p = loadPet(u, now())
            petDao.upsert(
                p.copy(
                    energy = (p.energy + GameRules.BREAK_ENERGY).coerceAtMost(GameRules.MAX_STAT),
                    happiness = (p.happiness + GameRules.BREAK_HAPPINESS).coerceAtMost(GameRules.MAX_STAT)
                )
            )
        }
        scheduleCloudSync()
    }

    suspend fun failFocus(startTime: Long, planned: Int, status: SessionStatus) {
        db.withTransaction {
            val u = uid(); if (u <= 0L) return@withTransaction
            val actual = ((now() - startTime) / 60_000).toInt()
            focusDao.insert(
                FocusSession(
                    userId = u, startTime = startTime, endTime = now(), plannedMinutes = planned,
                    actualMinutes = actual, status = status
                )
            )
            val penalty = if (status == SessionStatus.FAILED) GameRules.FOCUS_FAIL_PENALTY else GameRules.FOCUS_GIVE_UP_PENALTY
            grant(u, 0, 0, happinessDelta = -penalty)
        }
        scheduleCloudSync()
    }
}