package com.sentinelx.ui

import android.app.Application
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sentinelx.data.ScanRepository
import com.sentinelx.data.SecurityEvent
import com.sentinelx.data.Incident
import com.sentinelx.domain.Change
import com.sentinelx.domain.Assessment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

data class ScanState(
    val scanning: Boolean = false,
    val results: List<Assessment> = emptyList(),
    val lastScan: String? = null,
    val error: String? = null,
    val changes: List<Change> = emptyList(),
    val baseline: Boolean = false,
)

class ScanViewModel(app: Application) : AndroidViewModel(app) {
    var state by mutableStateOf(ScanState())
        private set
    val securityPatch: String = Build.VERSION.SECURITY_PATCH

    private val repository = ScanRepository(app)
    var events by mutableStateOf(emptyList<SecurityEvent>())
        private set

    var openIncidents by mutableStateOf(emptyList<Incident>())
        private set

    private var observers: Job? = null

    init { observe() }

    private fun observe() {
        observers?.cancel()
        val handler = CoroutineExceptionHandler { _, e ->
            state = state.copy(error = "تعذر فتح قاعدة البيانات: ${e.message}")
        }
        observers = viewModelScope.launch(handler) {
            supervisorScope {
                launch(handler) { repository.events().collect { events = it } }
                launch(handler) { repository.openIncidents().collect { openIncidents = it } }
            }
        }
    }

    fun scan() {
        if (state.scanning) return
        state = state.copy(scanning = true, error = null)
        viewModelScope.launch {
            state = try {
                val o = repository.runScan()
                repository.markNotified(o.pendingAlerts) // shown on screen
                if (observers?.isActive != true) observe()
                ScanState(results = o.results, changes = o.changes, baseline = o.baseline,
                    lastScan = DateFormat.getDateTimeInstance().format(Date(o.time)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.copy(scanning = false, error = "فشل الفحص: ${e.message}")
            }
        }
    }

    fun deleteData() {
        if (state.scanning) return
        state = state.copy(scanning = true, error = null)
        viewModelScope.launch {
            state = try {
                observers?.cancelAndJoin()
                repository.deleteAll()
                events = emptyList(); openIncidents = emptyList()
                observe()
                ScanState()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.copy(scanning = false, error = "تعذر حذف البيانات: ${e.message}")
            }
        }
    }
}
