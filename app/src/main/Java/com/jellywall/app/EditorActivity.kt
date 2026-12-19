package com.jellywall.app

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.UUID

class EditorActivity : AppCompatActivity() {
    private lateinit var maskCanvas: MaskDrawingView
    private lateinit var seekViscosity: SeekBar
    private lateinit var seekIntensity: SeekBar
    private lateinit var projectId: String
    private lateinit var projectName: String

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { loadSelectedImage(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_editor)
        projectId = intent.getStringExtra("PROJECT_ID") ?: UUID.randomUUID().toString()
        projectName = intent.getStringExtra("WALLPAPER_NAME") ?: "Wallpaper Baru"
        findViewById<TextView>(R.id.tvProjectName).text = projectName
        maskCanvas = findViewById(R.id.maskCanvas)
        seekViscosity = findViewById(R.id.seekViscosity)
        seekIntensity = findViewById(R.id.seekIntensity)

        JellyStore.loadPhoto(this, projectId)?.let { photo ->
            maskCanvas.post {
                maskCanvas.setPhoto(photo)
                JellyStore.loadMask(this, projectId)?.let { mask ->
                    val scaled = Bitmap.createScaledBitmap(mask, maskCanvas.width, maskCanvas.height, true)
                    // Restore the previously saved selection into the drawing layer.
                    val canvas = android.graphics.Canvas(maskCanvas.getMaskBitmap() ?: return@post)
                    canvas.drawBitmap(scaled, 0f, 0f, null)
                }
            }
            seekViscosity.progress = JellyStore.getViscosity(this, projectId)
            seekIntensity.progress = JellyStore.getIntensity(this, projectId)
        }

        findViewById<Button>(R.id.btnPickPhoto).setOnClickListener { pickImageLauncher.launch("image/*") }
        findViewById<Button>(R.id.btnBrush).setOnClickListener { maskCanvas.setBrushMode(false); showMode(R.id.btnBrush) }
        findViewById<Button>(R.id.btnEraser).setOnClickListener { maskCanvas.setBrushMode(true); showMode(R.id.btnEraser) }
        findViewById<Button>(R.id.btnAuto).setOnClickListener {
            maskCanvas.setAutoMode()
            Toast.makeText(this, "Mode otomatis aktif. Ketuk objek yang ingin dipilih.", Toast.LENGTH_LONG).show()
            showMode(R.id.btnAuto)
        }
        findViewById<SeekBar>(R.id.seekBrushSize).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) { maskCanvas.setBrushSize(progress.toFloat().coerceAtLeast(8f)) }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        findViewById<Button>(R.id.btnSave).setOnClickListener { saveProject() }
        findViewById<Button>(R.id.btnPreview).setOnClickListener {
            if (saveProject()) startActivity(Intent(this, PreviewActivity::class.java).putExtra("PROJECT_ID", projectId))
        }
    }

    private fun showMode(activeId: Int) {
        listOf(R.id.btnBrush, R.id.btnEraser, R.id.btnAuto).forEach { id ->
            findViewById<Button>(id).backgroundTintList = ContextCompat.getColorStateList(
                this, if (id == activeId) R.color.jelly_accent else R.color.jelly_surface
            )
        }
    }

    private fun saveProject(): Boolean {
        val photo = maskCanvas.getPhotoBitmap()
        val mask = maskCanvas.getMaskBitmap()
        if (photo == null || mask == null) {
            Toast.makeText(this, "Pilih foto terlebih dahulu.", Toast.LENGTH_SHORT).show()
            return false
        }
        return try {
            JellyStore.saveProject(this, projectId, projectName, photo, mask, seekViscosity.progress, seekIntensity.progress)
            Toast.makeText(this, "Project berhasil disimpan.", Toast.LENGTH_SHORT).show()
            true
        } catch (_: Exception) {
            Toast.makeText(this, "Gagal menyimpan project.", Toast.LENGTH_SHORT).show()
            false
        }
    }

    private fun loadSelectedImage(uri: Uri) {
        try {
            contentResolver.openInputStream(uri)?.use { stream ->
                val source = BitmapFactory.decodeStream(stream) ?: return
                val maxSide = 1440
                val scale = minOf(1f, maxSide.toFloat() / maxOf(source.width, source.height))
                val scaled = Bitmap.createScaledBitmap(source, (source.width * scale).toInt().coerceAtLeast(1),
                    (source.height * scale).toInt().coerceAtLeast(1), true)
                maskCanvas.post { maskCanvas.setPhoto(Bitmap.createScaledBitmap(scaled, maskCanvas.width, maskCanvas.height, true)) }
            }
        } catch (_: Exception) {
            Toast.makeText(this, "Gagal memuat foto.", Toast.LENGTH_SHORT).show()
        }
    }
}
