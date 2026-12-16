package com.midterm.petfocus.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<User>>

    @Query("SELECT * FROM users WHERE id = :id")
    suspend fun get(id: Long): User?

    @Query("SELECT * FROM users ORDER BY id ASC LIMIT 1")
    suspend fun getFirst(): User?

    @Query("SELECT * FROM users WHERE LOWER(username) = LOWER(:username) LIMIT 1")
    suspend fun findByName(username: String): User?

    @Query("SELECT * FROM users WHERE firebaseUid = :uid LIMIT 1")
    suspend fun findByFirebaseUid(uid: String): User?

    @Insert
    suspend fun insert(user: User): Long

    @Update
    suspend fun update(user: User)

    @Delete
    suspend fun delete(user: User)
}

@Dao
interface PetDao {
    @Query("SELECT * FROM pet WHERE userId = :userId")
    fun observe(userId: Long): Flow<PetState?>

    @Query("SELECT * FROM pet WHERE userId = :userId")
    suspend fun get(userId: Long): PetState?

    @Upsert
    suspend fun upsert(pet: PetState)
}

@Dao
interface TaskDao {
    @Query(
        """SELECT * FROM tasks WHERE userId = :userId ORDER BY isDone ASC,
           CASE WHEN dueDate IS NULL THEN 1 ELSE 0 END, dueDate ASC, createdAt DESC"""
    )
    fun observeAll(userId: Long): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE userId = :userId")
    suspend fun getAll(userId: Long): List<Task>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: Long): Task?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: Task): Long

    @Update
    suspend fun update(task: Task)

    @Delete
    suspend fun delete(task: Task)

    @Query("DELETE FROM tasks WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: Long)

    @Query("DELETE FROM tasks WHERE parentId = :parentId AND isDone = 0")
    suspend fun deletePendingChildren(parentId: Long)

    @Query("SELECT COUNT(*) FROM tasks WHERE userId = :userId AND isDone = 1 AND completedAt >= :since")
    fun observeDoneSince(userId: Long, since: Long): Flow<Int>

    @Query("SELECT COALESCE(SUM(coinsEarned), 0) FROM tasks WHERE userId = :userId AND isDone = 1 AND completedAt >= :since")
    fun observeCoinsSince(userId: Long, since: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM tasks WHERE userId = :userId AND isDone = 1 AND difficulty = 'HARD' AND completedAt >= :since")
    fun observeHardDoneSince(userId: Long, since: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM tasks WHERE userId = :userId AND isDone = 1 AND completedAt >= :since")
    suspend fun countDoneSince(userId: Long, since: Long): Int

    @Query("SELECT COUNT(*) FROM tasks WHERE userId = :userId AND isDone = 0")
    suspend fun countPending(userId: Long): Int

    @Query("SELECT COUNT(*) FROM tasks WHERE userId = :userId AND isDone = 1 AND difficulty = 'HARD' AND completedAt >= :since")
    suspend fun countHardDoneSince(userId: Long, since: Long): Int

    @Query("SELECT completedAt FROM tasks WHERE userId = :userId AND isDone = 1 AND completedAt IS NOT NULL")
    fun observeCompletedTimes(userId: Long): Flow<List<Long>>

    @Query("SELECT COUNT(*) FROM tasks WHERE userId = :userId AND isDone = 0 AND dueDate IS NOT NULL AND dueDate + 86400000 <= :now")
    suspend fun countOverdue(userId: Long, now: Long): Int


    @Query("SELECT COUNT(*) FROM tasks WHERE userId = :userId AND isDone = 0 AND dueDate IS NOT NULL AND dueDate >= :dayStart AND dueDate < :dayStart + 86400000")
    suspend fun countDueOn(userId: Long, dayStart: Long): Int
}

@Dao
interface DailyDao {
    @Query("SELECT questId FROM daily_claims WHERE userId = :userId AND dayStart = :day")
    fun observeClaimed(userId: Long, day: Long): Flow<List<String>>

    @Query("SELECT * FROM daily_claims WHERE userId = :userId")
    suspend fun getAll(userId: Long): List<DailyClaim>

    @Query("SELECT COUNT(*) FROM daily_claims WHERE userId = :userId AND dayStart = :day AND questId = :questId")
    suspend fun isClaimed(userId: Long, day: Long, questId: String): Int

    @Query("SELECT dayStart FROM daily_claims WHERE userId = :userId AND questId = :questId")
    suspend fun daysClaimed(userId: Long, questId: String): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(claim: DailyClaim)
}

@Dao
interface BadgeDao {
    @Query("SELECT badgeId FROM badge_claims WHERE userId = :userId")
    fun observeClaimed(userId: Long): Flow<List<String>>

    @Query("SELECT * FROM badge_claims WHERE userId = :userId")
    suspend fun getAll(userId: Long): List<BadgeClaim>

    @Query("SELECT COUNT(*) FROM badge_claims WHERE userId = :userId AND badgeId = :id")
    suspend fun isClaimed(userId: Long, id: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(claim: BadgeClaim)
}

@Dao
interface OwnedItemDao {
    @Query("SELECT * FROM owned_items WHERE userId = :userId")
    fun observeAll(userId: Long): Flow<List<OwnedItem>>

    @Query("SELECT * FROM owned_items WHERE userId = :userId")
    suspend fun getAll(userId: Long): List<OwnedItem>

    @Query("SELECT * FROM owned_items WHERE userId = :userId AND itemId = :id")
    suspend fun get(userId: Long, id: String): OwnedItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: OwnedItem)

    @Query("UPDATE owned_items SET equipped = (itemId = :id) WHERE userId = :userId")
    suspend fun equipOnly(userId: Long, id: String)

    @Query("DELETE FROM owned_items WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: Long)
}

@Dao
interface FocusDao {
    @Insert
    suspend fun insert(session: FocusSession): Long

    @Query("SELECT * FROM focus_sessions WHERE userId = :userId")
    suspend fun getAll(userId: Long): List<FocusSession>

    @Query("DELETE FROM focus_sessions WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: Long)

    @Query("SELECT COALESCE(SUM(actualMinutes), 0) FROM focus_sessions WHERE userId = :userId AND status = 'COMPLETED' AND startTime >= :since")
    fun observeMinutesSince(userId: Long, since: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM focus_sessions WHERE userId = :userId AND status = 'COMPLETED' AND startTime >= :since")
    fun observeCompletedSince(userId: Long, since: Long): Flow<Int>

    @Query("SELECT COALESCE(SUM(actualMinutes), 0) FROM focus_sessions WHERE userId = :userId AND status = 'COMPLETED' AND startTime >= :since")
    suspend fun minutesSince(userId: Long, since: Long): Int

    @Query("SELECT COUNT(*) FROM focus_sessions WHERE userId = :userId AND status = 'COMPLETED' AND startTime >= :since")
    suspend fun completedSince(userId: Long, since: Long): Int

    @Query("SELECT * FROM focus_sessions WHERE userId = :userId AND status = 'COMPLETED' ORDER BY startTime")
    fun observeCompleted(userId: Long): Flow<List<FocusSession>>

    @Query("SELECT COUNT(*) FROM focus_sessions WHERE userId = :userId AND status != 'COMPLETED'")
    fun observeFailedCount(userId: Long): Flow<Int>
}