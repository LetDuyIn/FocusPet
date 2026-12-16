package com.midterm.petfocus.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class Difficulty(val label: String, val coins: Int, val exp: Int) {
    EASY("Dễ", 10, 15),
    MEDIUM("Vừa", 25, 40),
    HARD("Khó", 50, 80)
}

enum class SessionStatus { COMPLETED, FAILED, CANCELLED }

enum class Repeat(val label: String, val days: Int) {
    NONE("Không lặp", 0),
    DAILY("Hằng ngày", 1),
    WEEKLY("Hằng tuần", 7)
}

/** Tài khoản người dùng (liên kết Firebase qua firebaseUid, giữ id cục bộ cho 6 bảng con). */
@Entity(
    tableName = "users",
    indices = [Index(value = ["username"], unique = true)]
)
data class User(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val username: String,
    @ColumnInfo(defaultValue = "") val password: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val firebaseUid: String? = null
)

/** Trạng thái thú cưng và ví xu của từng user (quan hệ 1-1 qua userId). */
@Entity(
    tableName = "pet",
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class PetState(
    @PrimaryKey val userId: Long,
    val name: String = "Mimi",
    val level: Int = 1,
    val exp: Int = 0,
    val coins: Int = 50,
    val hunger: Float = 80f,
    val happiness: Float = 80f,
    val energy: Float = 80f,
    val cleanliness: Float = 80f,
    val lastUpdated: Long = System.currentTimeMillis(),
    val lastFeedAt: Long = 0,
    val lastCuddleAt: Long = 0,
    val lastCleanAt: Long = 0,
    val lastSleepAt: Long = 0
)

@Entity(
    tableName = "tasks",
    indices = [Index("userId")],
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long = 0,
    val title: String,
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val dueDate: Long? = null,
    val isDone: Boolean = false,
    val completedAt: Long? = null,
    val coinsEarned: Int = 0,
    val expEarned: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "NONE") val repeat: Repeat = Repeat.NONE,
    val parentId: Long? = null
)

@Entity(
    tableName = "daily_claims",
    primaryKeys = ["userId", "dayStart", "questId"],
    indices = [Index("userId")],
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class DailyClaim(
    val userId: Long,
    val dayStart: Long,
    val questId: String,
    val coins: Int,
    val claimedAt: Long
)

@Entity(
    tableName = "badge_claims",
    primaryKeys = ["userId", "badgeId"],
    indices = [Index("userId")],
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class BadgeClaim(
    val userId: Long,
    val badgeId: String,
    val claimedAt: Long
)

@Entity(
    tableName = "owned_items",
    primaryKeys = ["userId", "itemId"],
    indices = [Index("userId")],
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class OwnedItem(
    val userId: Long,
    val itemId: String,
    val equipped: Boolean = false
)

@Entity(
    tableName = "focus_sessions",
    indices = [Index("userId")],
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class FocusSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long = 0,
    val startTime: Long,
    val endTime: Long,
    val plannedMinutes: Int,
    val actualMinutes: Int,
    val status: SessionStatus,
    val coinsEarned: Int = 0,
    val expEarned: Int = 0
)