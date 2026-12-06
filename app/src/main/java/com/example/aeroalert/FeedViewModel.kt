package com.example.aeroalert

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class FeedViewModel(app: Application) : AndroidViewModel(app) {

    private val source: TelemetrySource = WebSocketSource("ws://10.0.2.2:8765")
    private val fallback: TelemetrySource = AssetSource(app)

    private val _logs = MutableStateFlow(
        listOf(
            TelemetryLog(-2, "Routine Scan", Severity.INFO, "10:15:00",
                latitude = 36.8065, longitude = 10.1815, description = "No anomalies detected."),
            TelemetryLog(-1, "System Boot", Severity.INFO, "10:00:00",
                description = "AXI Interconnect verified.")
        )
    )
    val logs: StateFlow<List<TelemetryLog>> = _logs.asStateFlow()

    init {
        viewModelScope.launch {
            var failures = 0
            while (true) {
                val src = if (failures >= 2) fallback else source
                try {
                    src.stream().collect { log ->
                        if (src === source) failures = 0
                        _logs.update { (listOf(log) + it).take(200) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) { }
                failures++
                delay(2000)
            }
        }
    }
}