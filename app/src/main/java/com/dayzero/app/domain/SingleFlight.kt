package com.dayzero.app.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** At most one running job: starting again cancels the previous one, so loops can never pile up. */
class SingleFlight(private val scope: CoroutineScope) {
    private var job: Job? = null

    @Synchronized fun restart(block: suspend CoroutineScope.() -> Unit) {
        job?.cancel()
        job = scope.launch(block = block)
    }

    @Synchronized fun cancel() { job?.cancel(); job = null }

    val isActive: Boolean @Synchronized get() = job?.isActive == true
}
