package com.example.aeroalert

import android.content.Context
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Replays real NPU frames saved from the bridge (works offline, no PC needed). */
class AssetSource(private val context: Context) : TelemetrySource {
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    override fun stream(): Flow<TelemetryLog> = flow {
        val lines = context.assets.open("frames.jsonl").bufferedReader()
            .readLines().filter { it.isNotBlank() }
        while (true) {
            for (line in lines) {
                delay(3000)
                emit(
                    WebSocketSource.parse(line).copy(
                        id = System.currentTimeMillis(),   // unique id for DiffUtil
                        timestamp = fmt.format(Date())
                    )
                )
            }
        }
    }
}