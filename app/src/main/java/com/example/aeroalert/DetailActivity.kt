package com.example.aeroalert

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import com.example.aeroalert.databinding.ActivityDetailBinding
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.core.content.ContextCompat
class DetailActivity : AppCompatActivity() {

    companion object { const val EXTRA_LOG = "TELEMETRY_DATA" }

    private lateinit var b: ActivityDetailBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityDetailBinding.inflate(layoutInflater)
        setContentView(b.root)

        val log = IntentCompat.getSerializableExtra(intent, EXTRA_LOG, TelemetryLog::class.java)
        if (log == null) { finish(); return }
        b.detailTitle.text = log.title
        b.detailCoords.text = getString(
            R.string.location_fmt,
            if (log.hasLocation) "%.4f, %.4f".format(log.latitude, log.longitude)
            else log.sector ?: getString(R.string.na)
        )
        b.detailConfidence.text = getString(
            R.string.confidence_fmt,
            log.confidence?.let { "%.1f%%".format(it * 100) } ?: getString(R.string.na)
        )
        b.detailTime.text = getString(R.string.timestamp_fmt, log.timestamp)
        b.detailDesc.text = log.description

        val critical = log.severity == Severity.CRITICAL
        b.detailTitle.setTextColor(
            ContextCompat.getColor(this, if (critical) R.color.alert else R.color.text_primary)
        )
        b.detailConfidence.setTextColor(
            ContextCompat.getColor(this, if (critical) R.color.alert else R.color.ok)
        )

        if (log.hasLocation) {
            b.btnNavigate.visibility = View.VISIBLE
            b.btnNavigate.setOnClickListener { openMap(log.latitude!!, log.longitude!!) }
        } else {
            b.btnNavigate.visibility = View.GONE
        }

        log.maskBase64?.let {
            val bytes = Base64.decode(it, Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (bmp != null) {
                b.imgMask.setImageBitmap(bmp)
                b.imgMask.visibility = View.VISIBLE
            }
        }
    }

    private fun openMap(lat: Double, lon: Double) {
        val geo = Uri.parse("geo:$lat,$lon?q=$lat,$lon(${Uri.encode("FIRE ALERT")})")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, geo))           // any maps app
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/maps/search/?api=1&query=$lat,$lon")))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, R.string.no_map_or_browser, Toast.LENGTH_LONG).show()
            }
        }
    }
}