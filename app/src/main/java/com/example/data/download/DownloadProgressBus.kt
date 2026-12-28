package com.example.data.download

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 下载进度总线。Service 只推快照，界面订阅；界面重建后取当前值即可恢复进度。
 */
object DownloadProgressBus {

    data class State(
        val queued: Int = 0,
        val finished: Int = 0,
        val failed: Int = 0,
        val total: Int = 0,
        val active: DownloadTask.Snapshot? = null,
        val ratio: Float = 0f,
        val failure: String? = null,
        val expiredSource: String? = null,
        val restricted: Boolean = false
    ) {
        fun isIdle(): Boolean = active == null && queued == 0
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    fun currentState(): State = _state.value

    internal fun publish(state: State) {
        _state.value = state
    }
}
