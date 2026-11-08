package com.dayzero.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY id") suspend fun getAll(): List<TaskEntity>
    @Insert suspend fun insertAll(list: List<TaskEntity>)
    @Query("DELETE FROM tasks") suspend fun clear()
    @Insert suspend fun insert(task: TaskEntity): Long
    @Update suspend fun update(task: TaskEntity)
    @Query("DELETE FROM tasks WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM tasks WHERE id = :id") suspend fun get(id: Long): TaskEntity?
    @Query("SELECT * FROM tasks ORDER BY deadline ASC") fun observeAll(): Flow<List<TaskEntity>>
    @Query("SELECT * FROM tasks WHERE status != 'DONE'") suspend fun getActive(): List<TaskEntity>

    /**
     * Tasks due in the window, plus anything older that is still unfinished (i.e. overdue).
     * Written as two disjoint index-friendly branches (deadline range / unfinished-and-earlier) instead of one OR,
     * which SQLite can only answer by walking the whole deadline index. Order matches the former query exactly
     * (deadline, then rowid) so display order cannot change.
     */
    @Query(
        "SELECT * FROM tasks WHERE deadline >= :start AND deadline < :end " +
            "UNION ALL SELECT * FROM tasks WHERE status IN ('NOT_STARTED','IN_PROGRESS') AND deadline < :start " +
            "ORDER BY deadline ASC, id ASC",
    )
    fun observeForDay(start: Long, end: Long): Flow<List<TaskEntity>>

    /**
     * Exactly what the Tasks board needs: every unfinished task, plus tasks finished inside [from, to)
     * (same "completedAt, else deadline" rule the board applies). Older finished tasks stay in the database
     * and in History but are no longer loaded into memory on every change.
     */
    @Query(
        "SELECT * FROM tasks WHERE status IN ('NOT_STARTED','IN_PROGRESS') " +
            "OR (status = 'DONE' AND COALESCE(completedAt, deadline) >= :from AND COALESCE(completedAt, deadline) < :to) " +
            "ORDER BY deadline ASC, id ASC",
    )
    fun observeBoard(from: Long, to: Long): Flow<List<TaskEntity>>
}

@Dao
interface TaskHistoryDao {
    @Query("SELECT * FROM task_history ORDER BY id") suspend fun getAll(): List<TaskHistoryEntity>
    @Insert suspend fun insertAll(list: List<TaskHistoryEntity>)
    @Query("DELETE FROM task_history") suspend fun clear()
    @Insert suspend fun insert(entry: TaskHistoryEntity)
    @Query("SELECT * FROM task_history WHERE dayKey BETWEEN :fromKey AND :toKey ORDER BY timestamp DESC, id DESC LIMIT 1000")
    fun observeBetween(fromKey: String, toKey: String): Flow<List<TaskHistoryEntity>>
    /** One page of a date range, newest first. The UI raises [limit] as the user scrolls. */
    @Query("SELECT * FROM task_history WHERE dayKey BETWEEN :fromKey AND :toKey ORDER BY timestamp DESC, id DESC LIMIT :limit")
    fun observePage(fromKey: String, toKey: String, limit: Int): Flow<List<TaskHistoryEntity>>
    /** Whole table, newest first. For wide ranges a sequential scan with a top-N sort beats walking the dayKey index row by row. */
    @Query("SELECT * FROM task_history ORDER BY timestamp DESC, id DESC LIMIT :limit")
    fun observeAllPage(limit: Int): Flow<List<TaskHistoryEntity>>
    @Query("SELECT * FROM task_history ORDER BY timestamp DESC, id DESC LIMIT 1000") fun observeAll(): Flow<List<TaskHistoryEntity>>
    @Query("SELECT * FROM task_history WHERE taskId = :taskId ORDER BY timestamp DESC, id DESC")
    fun observeForTask(taskId: Long): Flow<List<TaskHistoryEntity>>
}

@Dao
interface AppUsageDao {
    @Query("SELECT * FROM app_usage ORDER BY id") suspend fun getAll(): List<AppUsageEntity>
    @Insert suspend fun insertAll(list: List<AppUsageEntity>)
    @Query("DELETE FROM app_usage") suspend fun clear()
    @Query("DELETE FROM app_usage WHERE dayKey < :dayKey") suspend fun pruneBefore(dayKey: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(usage: AppUsageEntity)
    @Query("SELECT * FROM app_usage WHERE packageName = :pkg AND dayKey = :dayKey")
    suspend fun get(pkg: String, dayKey: String): AppUsageEntity?
    @Query("SELECT * FROM app_usage WHERE dayKey = :dayKey ORDER BY usageMs DESC")
    fun observeForDay(dayKey: String): Flow<List<AppUsageEntity>>
    @Query("SELECT COALESCE(SUM(usageMs), 0) FROM app_usage WHERE dayKey = :dayKey AND packageName != '*total*'")
    fun observeTotalMs(dayKey: String): Flow<Long>
    @Query("SELECT COALESCE(SUM(usageMs), 0) FROM app_usage WHERE dayKey = :dayKey AND packageName = '*total*'")
    fun observeTotalScreenMs(dayKey: String): Flow<Long>
    @Query("SELECT * FROM app_usage WHERE dayKey BETWEEN :fromKey AND :toKey")
    fun observeBetween(fromKey: String, toKey: String): Flow<List<AppUsageEntity>>
}

@Dao
interface UsageLimitDao {
    @Query("SELECT * FROM usage_limits ORDER BY packageName") suspend fun getAll(): List<UsageLimitEntity>
    @Insert suspend fun insertAll(list: List<UsageLimitEntity>)
    @Query("DELETE FROM usage_limits") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(limit: UsageLimitEntity)
    @Delete suspend fun delete(limit: UsageLimitEntity)
    @Query("DELETE FROM usage_limits WHERE packageName = :pkg") suspend fun deleteByPackage(pkg: String)
    @Query("SELECT * FROM usage_limits ORDER BY appLabel COLLATE NOCASE")
    fun observeAll(): Flow<List<UsageLimitEntity>>
    @Query("SELECT * FROM usage_limits WHERE enabled = 1") suspend fun getEnabled(): List<UsageLimitEntity>
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY dayKey") suspend fun getAll(): List<BudgetEntity>
    @Insert suspend fun insertAll(list: List<BudgetEntity>)
    @Query("DELETE FROM budgets") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(budget: BudgetEntity)
    @Query("SELECT * FROM budgets WHERE dayKey = :dayKey") fun observe(dayKey: String): Flow<BudgetEntity?>
    @Query("SELECT * FROM budgets WHERE dayKey = :dayKey") suspend fun get(dayKey: String): BudgetEntity?
    /** The limit in force on a day: its own row, else the latest earlier one, else none (null). */
    @Query("SELECT limitMinor FROM budgets WHERE dayKey <= :dayKey ORDER BY dayKey DESC LIMIT 1")
    suspend fun limitFor(dayKey: String): Long?
    @Query("SELECT limitMinor FROM budgets WHERE dayKey <= :dayKey ORDER BY dayKey DESC LIMIT 1")
    fun observeLimitFor(dayKey: String): Flow<Long?>
    @Query("SELECT * FROM budgets WHERE dayKey BETWEEN :fromKey AND :toKey")
    fun observeBetween(fromKey: String, toKey: String): Flow<List<BudgetEntity>>
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY id") suspend fun getAll(): List<TransactionEntity>
    @Insert suspend fun insertAll(list: List<TransactionEntity>)
    @Query("DELETE FROM transactions") suspend fun clear()
    /** Returns -1 when the unique dedupeKey already exists (duplicate notification). */
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(t: TransactionEntity): Long
    @Update suspend fun update(t: TransactionEntity)
    @Query("DELETE FROM transactions WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM transactions WHERE id = :id") suspend fun get(id: Long): TransactionEntity?
    @Query("SELECT * FROM transactions WHERE dayKey = :dayKey ORDER BY timestamp DESC, id DESC")
    fun observeForDay(dayKey: String): Flow<List<TransactionEntity>>
    @Query("SELECT * FROM transactions WHERE dayKey BETWEEN :fromKey AND :toKey ORDER BY timestamp DESC, id DESC LIMIT 1000")
    fun observeBetween(fromKey: String, toKey: String): Flow<List<TransactionEntity>>
    /** One page of a date range, newest first. The UI raises [limit] as the user scrolls. */
    @Query("SELECT * FROM transactions WHERE dayKey BETWEEN :fromKey AND :toKey ORDER BY timestamp DESC, id DESC LIMIT :limit")
    fun observePage(fromKey: String, toKey: String, limit: Int): Flow<List<TransactionEntity>>
    @Query("SELECT * FROM transactions ORDER BY timestamp DESC, id DESC LIMIT :limit")
    fun observeAllPage(limit: Int): Flow<List<TransactionEntity>>
    @Query("SELECT COALESCE(SUM(amountMinor), 0) FROM transactions WHERE dayKey = :dayKey AND type = 'EXPENSE'")
    suspend fun spentFor(dayKey: String): Long
    @Query("SELECT * FROM transactions WHERE dedupeKey = :key LIMIT 1") suspend fun findByDedupeKey(key: String): TransactionEntity?
    @Query("SELECT * FROM transactions WHERE amountMinor = :amount AND timestamp BETWEEN :from AND :to ORDER BY timestamp DESC")
    suspend fun findByAmountBetween(amount: Long, from: Long, to: Long): List<TransactionEntity>
    /** Real transactions only: failed and pending attempts are not counted. */
    @Query("SELECT COUNT(*) FROM transactions WHERE dayKey = :dayKey AND type IN ('EXPENSE','INCOME','REFUND','UNKNOWN')")
    fun observeCount(dayKey: String): Flow<Int>
    @Query("SELECT COUNT(*) FROM transactions WHERE type = 'UNKNOWN'") fun observeUnknownCount(): Flow<Int>
    @Query("SELECT COALESCE(SUM(amountMinor), 0) FROM transactions WHERE dayKey = :dayKey AND type = 'EXPENSE'")
    fun observeSpent(dayKey: String): Flow<Long>
    @Query("SELECT COALESCE(SUM(amountMinor), 0) FROM transactions WHERE dayKey BETWEEN :fromKey AND :toKey AND type = 'EXPENSE'")
    fun observeSpentBetween(fromKey: String, toKey: String): Flow<Long>
}

@Dao
interface NotificationSeenDao {
    /** Returns -1 if this exact notification was already handled. Doubles as an atomic check-and-set. */
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(e: NotificationSeenEntity): Long
    @Query("DELETE FROM notification_seen WHERE fingerprint = :fp") suspend fun delete(fp: String)
    @Query("DELETE FROM notification_seen WHERE seenAt < :before") suspend fun prune(before: Long)
}

@Dao
interface NotificationRuleDao {
    @Query("SELECT * FROM notification_rules ORDER BY packageName") suspend fun getAll(): List<NotificationRuleEntity>
    @Insert suspend fun insertAll(list: List<NotificationRuleEntity>)
    @Query("DELETE FROM notification_rules") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(rule: NotificationRuleEntity)
    @Delete suspend fun delete(rule: NotificationRuleEntity)
    @Query("SELECT * FROM notification_rules ORDER BY appLabel COLLATE NOCASE")
    fun observeAll(): Flow<List<NotificationRuleEntity>>
    @Query("SELECT * FROM notification_rules WHERE packageName = :pkg AND enabled = 1")
    suspend fun getEnabled(pkg: String): NotificationRuleEntity?
}

@Dao
interface SettingsDao {
    @Query("DELETE FROM user_settings") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun save(settings: UserSettingsEntity)
    @Query("SELECT * FROM user_settings WHERE id = 1") fun observe(): Flow<UserSettingsEntity?>
    @Query("SELECT * FROM user_settings WHERE id = 1") suspend fun get(): UserSettingsEntity?
}
