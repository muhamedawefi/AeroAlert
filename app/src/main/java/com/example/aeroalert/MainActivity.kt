package com.example.aeroalert

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.aeroalert.databinding.ActivityMainBinding
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import java.io.File

class MainActivity : AppCompatActivity() {

    companion object {
        // Tile footprint. Must match --bounds in bridge.py (south north west east)
        const val SOUTH = 36.70
        const val NORTH = 36.90
        const val WEST = 10.10
        const val EAST = 10.40
    }

    private lateinit var binding: ActivityMainBinding
    private val vm: FeedViewModel by viewModels()
    private var showMap = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // osmdroid config must happen BEFORE the MapView is inflated
        val cfg = Configuration.getInstance()
        cfg.load(this, getSharedPreferences("osmdroid", MODE_PRIVATE))
        cfg.userAgentValue = "AeroAlert/1.0 (university project; mohamed.awefisalhi@enetcom.u-sfax.tn)"
        cfg.osmdroidBasePath = File(cacheDir, "osmdroid")
        cfg.osmdroidTileCache = File(cfg.osmdroidBasePath, "tiles")

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // ---- list ----
        val lm = LinearLayoutManager(this)
        val adapter = LogAdapter { log -> openDetail(log) }
        binding.recyclerView.layoutManager = lm
        binding.recyclerView.adapter = adapter

        // ---- map ----
        val esri = object : XYTileSource(
            "EsriWorldImagery", 0, 18, 256, ".jpg",
            arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"),
            "Tiles © Esri"
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String =
                baseUrl + MapTileIndex.getZoom(pMapTileIndex) + "/" +
                        MapTileIndex.getY(pMapTileIndex) + "/" +
                        MapTileIndex.getX(pMapTileIndex)
        }
        binding.mapView.setTileSource(esri)
        binding.mapView.setMultiTouchControls(true)
        binding.mapView.controller.setZoom(11.0)
        binding.mapView.controller.setCenter(
            GeoPoint((SOUTH + NORTH) / 2, (WEST + EAST) / 2)
        )

        // ---- toggle ----
        binding.btnToggle.setOnClickListener {
            showMap = !showMap
            binding.recyclerView.visibility = if (showMap) View.GONE else View.VISIBLE
            binding.mapView.visibility = if (showMap) View.VISIBLE else View.GONE
            binding.imgSatellite.visibility = if (showMap) View.GONE else View.VISIBLE
            binding.btnToggle.setText(if (showMap) R.string.show_list else R.string.show_map)
        }

        // ---- data ----
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.logs.collect { logs ->
                    val wasAtTop = lm.findFirstVisibleItemPosition() <= 0
                    adapter.submitList(logs) {
                        if (wasAtTop) binding.recyclerView.scrollToPosition(0)
                    }
                    renderStatus(logs.firstOrNull())
                    renderMap(logs)
                }
            }
        }
    }

    private fun openDetail(log: TelemetryLog) {
        startActivity(
            Intent(this, DetailActivity::class.java)
                .putExtra(DetailActivity.EXTRA_LOG, log)
        )
    }

    private fun pin(color: Int): Drawable {
        val d = ContextCompat.getDrawable(this, R.drawable.ic_pin)!!.mutate()
        d.setTint(color)
        return d
    }

    private fun renderMap(logs: List<TelemetryLog>) {
        val map = binding.mapView
        map.overlays.clear()

        // 1) footprint of the area the satellite covered
        val a = GeoPoint(NORTH, WEST)
        val b = GeoPoint(NORTH, EAST)
        val c = GeoPoint(SOUTH, EAST)
        val d = GeoPoint(SOUTH, WEST)
        val footprint = Polygon().apply {
            points = listOf(a, b, c, d, a)
            fillPaint.color = Color.argb(30, 255, 82, 82)
            outlinePaint.color = Color.argb(200, 255, 82, 82)
            outlinePaint.strokeWidth = 3f
            title = "Monitored tile"
        }
        map.overlays.add(footprint)

        // 2) one pin per fire detection: newest = red, older = grey
        val detections = logs.filter { it.severity == Severity.CRITICAL && it.hasLocation }
        val newest = detections.firstOrNull()
        val red = ContextCompat.getColor(this, R.color.alert)
        val grey = Color.GRAY

        detections.asReversed().forEach { log ->   // draw old first so the red one is on top
            val marker = Marker(map).apply {
                position = GeoPoint(log.latitude!!, log.longitude!!)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                icon = pin(if (log === newest) red else grey)
                title = "${log.title}  ${log.timestamp}"
                setOnMarkerClickListener { _, _ -> openDetail(log); true }
            }
            map.overlays.add(marker)
        }
        map.invalidate()
    }

    private fun renderStatus(latest: TelemetryLog?) {
        val critical = latest?.severity == Severity.CRITICAL
        binding.tvLiveStatus.text = getString(
            if (critical) R.string.status_critical else R.string.status_live
        )
        binding.tvLiveStatus.setTextColor(
            ContextCompat.getColor(this, if (critical) R.color.alert else R.color.ok)
        )
    }

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
    }

    override fun onPause() {
        binding.mapView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        binding.mapView.onDetach()
        super.onDestroy()
    }
}