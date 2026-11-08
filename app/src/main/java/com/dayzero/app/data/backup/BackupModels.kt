package com.dayzero.app.data.backup

import com.dayzero.app.data.local.AppUsageEntity
import com.dayzero.app.data.local.BudgetEntity
import com.dayzero.app.data.local.NotificationRuleEntity
import com.dayzero.app.data.local.TaskEntity
import com.dayzero.app.data.local.TaskHistoryEntity
import com.dayzero.app.data.local.TransactionEntity
import com.dayzero.app.data.local.UsageLimitEntity
import com.dayzero.app.data.local.UserSettingsEntity

/** Everything that is the user's own data. Deliberately excludes notification fingerprints. */
data class BackupData(
    val createdAt: Long,
    val dbVersion: Int,
    val tasks: List<TaskEntity>,
    val history: List<TaskHistoryEntity>,
    val usageLimits: List<UsageLimitEntity>,
    val appUsage: List<AppUsageEntity>,
    val budgets: List<BudgetEntity>,
    val transactions: List<TransactionEntity>,
    val paymentApps: List<NotificationRuleEntity>,
    val settings: UserSettingsEntity?,
) {
    fun counts() = BackupCounts(tasks.size, history.size, usageLimits.size, appUsage.size, budgets.size, transactions.size, paymentApps.size)
}

data class BackupCounts(
    val tasks: Int, val history: Int, val usageLimits: Int, val appUsage: Int,
    val budgets: Int, val transactions: Int, val paymentApps: Int,
)

class BackupException(message: String) : Exception(message)
