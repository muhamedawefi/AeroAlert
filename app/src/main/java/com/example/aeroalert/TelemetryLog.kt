package com.example.aeroalert

import java.io.Serializable

enum class Severity { INFO, WARNING, CRITICAL }

data class TelemetryLog(
    val id: Long,
    val title: String,
    val severity: Severity,
    val timestamp: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val sector: String? = null,
    val confidence: Float? = null,
    val maskBase64: String? = null,
    val description: String
) : Serializable {
    val hasLocation: Boolean get() = latitude != null && longitude != null
}