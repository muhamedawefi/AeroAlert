package com.example.aeroalert

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

interface TelemetrySource {
    fun stream(): Flow<TelemetryLog>
}

class SimulatedSource : TelemetrySource {
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    override fun stream(): Flow<TelemetryLog> = flow {
        var n = 0L
        while (true) {
            delay(3000)
            n++
            val now = fmt.format(Date())
            emit(
                if (n % 3 == 0L) TelemetryLog(
                    id = n, title = "FIRE DETECTED", severity = Severity.CRITICAL,
                    timestamp = now, latitude = 36.8180, longitude = 10.3050,
                    confidence = 0.99f,
                    description = "High-confidence fire signature detected. Thermal anomaly confirmed."
                ) else TelemetryLog(
                    id = n, title = "Data Packet Received", severity = Severity.INFO,
                    timestamp = now, sector = "Sector 4",
                    description = "AXI-Stream DMA transfer complete. NPU idle."
                )
            )
        }
    }
}