package com.dayzero.app.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dayzero.app.data.backup.BackupCounts
import com.dayzero.app.data.backup.BackupData
import com.dayzero.app.data.backup.BackupException
import com.dayzero.app.data.backup.BackupRepository
import com.dayzero.app.data.repo.RecoveryCoordinator
import com.dayzero.app.domain.health.HealthEvaluator
import com.dayzero.app.domain.health.HealthRow
import com.dayzero.app.health.DeviceHealthChecker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class SystemUi(
    val rows: List<HealthRow> = emptyList(),
    val refreshing: Boolean = false,
    val message: String? = null,
    /** A validated backup waiting for the user's explicit confirmation. Nothing has been changed yet. */
    val pendingRestore: BackupData? = null,
)

@HiltViewModel
class SystemViewModel @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val checker: DeviceHealthChecker,
    private val recovery: RecoveryCoordinator,
    private val backup: BackupRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(SystemUi())
    val ui: StateFlow<SystemUi> = _ui

    /** [reconcile] = also run the recovery routine, so the timestamps reflect a check made right now. */
    fun refresh(reconcile: Boolean) {
        viewModelScope.launch {
            _ui.update { it.copy(refreshing = true) }
            val report = if (reconcile) runCatching { recovery.recover() }.getOrNull() else null
            val rows = HealthEvaluator.evaluate(checker.inputs())
            _ui.update {
                it.copy(
                    rows = rows, refreshing = false,
                    message = when {
                        report == null -> it.message
                        report.ok -> "Checked just now."
                        else -> "Some checks failed: ${report.failed.joinToString()}."
                    },
                )
            }
        }
    }

    fun export(uri: Uri) {
        viewModelScope.launch {
            val msg = try {
                val c: BackupCounts = withContext(Dispatchers.IO) {
                    val out = ctx.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot open the file.")
                    out.use { backup.export(it) }
                }
                "Backup saved: ${c.tasks} tasks, ${c.transactions} transactions, ${c.history} history entries."
            } catch (e: Exception) { "Backup failed: ${e.message ?: "unknown error"}" }
            _ui.update { it.copy(message = msg) }
        }
    }

    fun openForRestore(uri: Uri) {
        viewModelScope.launch {
            try {
                val data = withContext(Dispatchers.IO) {
                    val input = ctx.contentResolver.openInputStream(uri) ?: throw BackupException("Cannot open the file.")
                    input.use { backup.read(it) }
                }
                _ui.update { it.copy(pendingRestore = data, message = null) }
            } catch (e: BackupException) {
                _ui.update { it.copy(message = "Not restored. ${e.message}") }
            } catch (e: Exception) {
                _ui.update { it.copy(message = "Not restored. The file could not be read.") }
            }
        }
    }

    fun cancelRestore() = _ui.update { it.copy(pendingRestore = null) }

    fun confirmRestore() {
        val data = _ui.value.pendingRestore ?: return
        viewModelScope.launch {
            val msg = try { backup.restore(data); "Backup restored." } catch (e: Exception) { "Restore failed; your existing data was not changed." }
            _ui.update { it.copy(pendingRestore = null, message = msg) }
            refresh(reconcile = false)
        }
    }
}
