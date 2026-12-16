package com.midterm.petfocus.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

data class CloudUserSnapshot(
    val pet: PetState?,
    val tasks: List<Task>,
    val ownedItems: List<OwnedItem>,
    val focusSessions: List<FocusSession>,
    val badgeClaims: List<BadgeClaim>,
    val dailyClaims: List<DailyClaim>
)

class FirebaseSyncManager {
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()

    fun currentUid(): String? = auth.currentUser?.uid

    suspend fun register(email: String, password: String): String {
        try {
            val res = auth.createUserWithEmailAndPassword(email.trim(), password).await()
            return res.user?.uid ?: throw IllegalStateException("Không lấy được mã tài khoản Firebase.")
        } catch (e: Exception) {
            throw IllegalArgumentException(mapAuthError(e))
        }
    }

    suspend fun login(email: String, password: String): String {
        try {
            val res = auth.signInWithEmailAndPassword(email.trim(), password).await()
            return res.user?.uid ?: throw IllegalStateException("Đăng nhập thất bại.")
        } catch (e: Exception) {
            throw IllegalArgumentException(mapAuthError(e))
        }
    }

    fun logout() {
        auth.signOut()
    }

    suspend fun pushAllData(
        firebaseUid: String,
        email: String,
        pet: PetState?,
        tasks: List<Task>,
        ownedItems: List<OwnedItem>,
        focusSessions: List<FocusSession>,
        badgeClaims: List<BadgeClaim>,
        dailyClaims: List<DailyClaim>
    ) {
        val petMap = pet?.let {
            mapOf(
                "name" to it.name,
                "level" to it.level,
                "exp" to it.exp,
                "coins" to it.coins,
                "hunger" to it.hunger,
                "happiness" to it.happiness,
                "energy" to it.energy,
                "cleanliness" to it.cleanliness,
                "lastUpdated" to it.lastUpdated,
                "lastFeedAt" to it.lastFeedAt,
                "lastCuddleAt" to it.lastCuddleAt,
                "lastCleanAt" to it.lastCleanAt,
                "lastSleepAt" to it.lastSleepAt
            )
        }

        val taskList = tasks.map {
            mapOf(
                "title" to it.title,
                "difficulty" to it.difficulty.name,
                "dueDate" to it.dueDate,
                "isDone" to it.isDone,
                "completedAt" to it.completedAt,
                "coinsEarned" to it.coinsEarned,
                "expEarned" to it.expEarned,
                "createdAt" to it.createdAt,
                "repeat" to it.repeat.name
            )
        }

        val itemList = ownedItems.map {
            mapOf("itemId" to it.itemId, "equipped" to it.equipped)
        }

        val sessionList = focusSessions.map {
            mapOf(
                "startTime" to it.startTime,
                "endTime" to it.endTime,
                "plannedMinutes" to it.plannedMinutes,
                "actualMinutes" to it.actualMinutes,
                "status" to it.status.name,
                "coinsEarned" to it.coinsEarned,
                "expEarned" to it.expEarned
            )
        }

        val badgeList = badgeClaims.map {
            mapOf("badgeId" to it.badgeId, "claimedAt" to it.claimedAt)
        }

        val dailyList = dailyClaims.map {
            mapOf(
                "dayStart" to it.dayStart,
                "questId" to it.questId,
                "coins" to it.coins,
                "claimedAt" to it.claimedAt
            )
        }

        val payload = mapOf(
            "email" to email,
            "updatedAt" to System.currentTimeMillis(),
            "pet" to petMap,
            "tasks" to taskList,
            "ownedItems" to itemList,
            "focusSessions" to sessionList,
            "badgeClaims" to badgeList,
            "dailyClaims" to dailyList
        )

        firestore.collection("users")
            .document(firebaseUid)
            .set(payload, SetOptions.merge())
            .await()
    }

    suspend fun pullAllData(firebaseUid: String, localUserId: Long): CloudUserSnapshot? {
        val doc = firestore.collection("users").document(firebaseUid).get().await()
        if (!doc.exists()) return null

        val petRaw = doc.get("pet") as? Map<*, *>
        val pet = petRaw?.let {
            PetState(
                userId = localUserId,
                name = (it["name"] as? String) ?: "Mimi",
                level = (it["level"] as? Number)?.toInt() ?: 1,
                exp = (it["exp"] as? Number)?.toInt() ?: 0,
                coins = (it["coins"] as? Number)?.toInt() ?: 50,
                hunger = (it["hunger"] as? Number)?.toFloat() ?: 80f,
                happiness = (it["happiness"] as? Number)?.toFloat() ?: 80f,
                energy = (it["energy"] as? Number)?.toFloat() ?: 80f,
                cleanliness = (it["cleanliness"] as? Number)?.toFloat() ?: 80f,
                lastUpdated = (it["lastUpdated"] as? Number)?.toLong() ?: System.currentTimeMillis(),
                lastFeedAt = (it["lastFeedAt"] as? Number)?.toLong() ?: 0L,
                lastCuddleAt = (it["lastCuddleAt"] as? Number)?.toLong() ?: 0L,
                lastCleanAt = (it["lastCleanAt"] as? Number)?.toLong() ?: 0L,
                lastSleepAt = (it["lastSleepAt"] as? Number)?.toLong() ?: 0L
            )
        }

        val tasks = (doc.get("tasks") as? List<*>)?.mapNotNull { entry ->
            val it = entry as? Map<*, *> ?: return@mapNotNull null
            Task(
                userId = localUserId,
                title = (it["title"] as? String) ?: "",
                difficulty = runCatching { Difficulty.valueOf((it["difficulty"] as? String) ?: "MEDIUM") }
                    .getOrDefault(Difficulty.MEDIUM),
                dueDate = (it["dueDate"] as? Number)?.toLong(),
                isDone = (it["isDone"] as? Boolean) ?: false,
                completedAt = (it["completedAt"] as? Number)?.toLong(),
                coinsEarned = (it["coinsEarned"] as? Number)?.toInt() ?: 0,
                expEarned = (it["expEarned"] as? Number)?.toInt() ?: 0,
                createdAt = (it["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis(),
                repeat = runCatching { Repeat.valueOf((it["repeat"] as? String) ?: "NONE") }
                    .getOrDefault(Repeat.NONE)
            )
        } ?: emptyList()

        val ownedItems = (doc.get("ownedItems") as? List<*>)?.mapNotNull { entry ->
            val it = entry as? Map<*, *> ?: return@mapNotNull null
            val itemId = it["itemId"] as? String ?: return@mapNotNull null
            OwnedItem(
                userId = localUserId,
                itemId = itemId,
                equipped = (it["equipped"] as? Boolean) ?: false
            )
        } ?: emptyList()

        val focusSessions = (doc.get("focusSessions") as? List<*>)?.mapNotNull { entry ->
            val it = entry as? Map<*, *> ?: return@mapNotNull null
            FocusSession(
                userId = localUserId,
                startTime = (it["startTime"] as? Number)?.toLong() ?: 0L,
                endTime = (it["endTime"] as? Number)?.toLong() ?: 0L,
                plannedMinutes = (it["plannedMinutes"] as? Number)?.toInt() ?: 25,
                actualMinutes = (it["actualMinutes"] as? Number)?.toInt() ?: 25,
                status = runCatching { SessionStatus.valueOf((it["status"] as? String) ?: "COMPLETED") }
                    .getOrDefault(SessionStatus.COMPLETED),
                coinsEarned = (it["coinsEarned"] as? Number)?.toInt() ?: 0,
                expEarned = (it["expEarned"] as? Number)?.toInt() ?: 0
            )
        } ?: emptyList()

        val badgeClaims = (doc.get("badgeClaims") as? List<*>)?.mapNotNull { entry ->
            val it = entry as? Map<*, *> ?: return@mapNotNull null
            val badgeId = it["badgeId"] as? String ?: return@mapNotNull null
            BadgeClaim(
                userId = localUserId,
                badgeId = badgeId,
                claimedAt = (it["claimedAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
            )
        } ?: emptyList()

        val dailyClaims = (doc.get("dailyClaims") as? List<*>)?.mapNotNull { entry ->
            val it = entry as? Map<*, *> ?: return@mapNotNull null
            val questId = it["questId"] as? String ?: return@mapNotNull null
            DailyClaim(
                userId = localUserId,
                dayStart = (it["dayStart"] as? Number)?.toLong() ?: 0L,
                questId = questId,
                coins = (it["coins"] as? Number)?.toInt() ?: 0,
                claimedAt = (it["claimedAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
            )
        } ?: emptyList()

        return CloudUserSnapshot(pet, tasks, ownedItems, focusSessions, badgeClaims, dailyClaims)
    }

    private fun mapAuthError(e: Exception): String {
        val code = (e as? FirebaseAuthException)?.errorCode ?: ""
        return when (code) {
            "ERROR_INVALID_EMAIL" -> "Email không đúng định dạng."
            "ERROR_EMAIL_ALREADY_IN_USE" -> "Email này đã được đăng ký tài khoản khác."
            "ERROR_WEAK_PASSWORD" -> "Mật khẩu phải có ít nhất 6 ký tự."
            "ERROR_USER_NOT_FOUND", "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
                "Sai email hoặc mật khẩu."
            else -> e.localizedMessage ?: "Lỗi kết nối máy chủ Firebase."
        }
    }
}