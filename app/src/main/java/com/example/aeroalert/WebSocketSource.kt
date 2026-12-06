package com.example.aeroalert

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import okhttp3.*
import org.json.JSONObject

class WebSocketSource(private val url: String) : TelemetrySource {

    override fun stream(): Flow<TelemetryLog> = callbackFlow {
        val client = OkHttpClient()
        val ws = client.newWebSocket(
            Request.Builder().url(url).build(),
            object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    runCatching { parse(text) }.onSuccess { trySend(it) }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, r: Response?) {
                    close(t)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    close()
                }
            })
        awaitClose { ws.cancel(); client.dispatcher.executorService.shutdown() }
    }

    companion object {
        fun parse(text: String): TelemetryLog {
            val o = JSONObject(text)
            return TelemetryLog(
                id = o.getLong("id"),
                title = o.getString("title"),
                severity = Severity.valueOf(o.getString("severity")),
                timestamp = o.getString("timestamp"),
                latitude = if (o.has("lat")) o.getDouble("lat") else null,
                longitude = if (o.has("lon")) o.getDouble("lon") else null,
                sector = o.optString("sector").takeIf { it.isNotEmpty() },
                confidence = if (o.has("confidence")) o.getDouble("confidence").toFloat() else null,
                maskBase64 = o.optString("mask").takeIf { it.isNotEmpty() },
                description = o.getString("description")
            )
        }
    }
}