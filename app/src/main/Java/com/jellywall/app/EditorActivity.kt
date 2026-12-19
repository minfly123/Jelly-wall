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
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import java.nio.ByteOrder
import java.util.UUID

class EditorActivity : AppCompatActivity() {
    private lateinit var maskCanvas: MaskDrawingView
    private lateinit var seekViscosity: SeekBar
    private lateinit var seekIntensity: SeekBar
    private lateinit var projectId: String
    private lateinit var projectName: String

    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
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
                JellyStore.loadMask(this, projectId)?.let { maskCanvas.setMaskBitmap(it) }
            }
            seekViscosity.progress = JellyStore.getViscosity(this, projectId)
            seekIntensity.progress = JellyStore.getIntensity(this, projectId)
        }

        findViewById<Button>(R.id.btnPickPhoto).setOnClickListener { picker.launch("image/*") }
        findViewById<Button>(R.id.btnBrush).setOnClickListener {
            maskCanvas.setBrushMode(false); showMode(R.id.btnBrush)
        }
        findViewById<Button>(R.id.btnEraser).setOnClickListener {
            maskCanvas.setBrushMode(true); showMode(R.id.btnEraser)
        }
        findViewById<Button>(R.id.btnAuto).setOnClickListener { detectPerson() }
        findViewById<SeekBar>(R.id.seekBrushSize).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                maskCanvas.setBrushSize(progress.toFloat().coerceAtLeast(8f))
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        findViewById<Button>(R.id.btnSave).setOnClickListener { saveProject() }
        findViewById<Button>(R.id.btnPreview).setOnClickListener {
            if (saveProject()) startActivity(Intent(this, PreviewActivity::class.java)
                .putExtra("PROJECT_ID", projectId))
        }
    }

    private fun detectPerson() {
        val photo = maskCanvas.getPhotoBitmap()
        if (photo == null) {
            Toast.makeText(this, "Pilih foto terlebih dahulu.", Toast.LENGTH_SHORT).show()
            return
        }
        val button = findViewById<Button>(R.id.btnAuto)
        button.isEnabled = false
        button.text = "Mendeteksi..."
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .enableRawSizeMask()
            .build()
        val segmenter = Segmentation.getClient(options)
        segmenter.process(InputImage.fromBitmap(photo, 0))
            .addOnSuccessListener { result ->
                val confidence = result.buffer
                confidence.rewind()
                confidence.order(ByteOrder.nativeOrder())
                val w = result.width
                val h = result.height
                val pixels = IntArray(w * h)
                for (i in pixels.indices) {
                    val value = if (confidence.hasRemaining()) confidence.float else 0f
                    val alpha = (((value - 0.28f) / 0.52f) * 255f).toInt().coerceIn(0, 255)
                    pixels[i] = (alpha shl 24) or 0x00FFFFFF
                }
                val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                mask.setPixels(pixels, 0, w, 0, 0, w, h)
                maskCanvas.setMaskBitmap(mask)
                Toast.makeText(this, "Deteksi orang selesai. Rapikan tepi dengan kuas/penghapus.", Toast.LENGTH_LONG).show()
            }
            .addOnFailureListener {
                Toast.makeText(this, "Deteksi gagal. Coba foto lain atau gunakan kuas.", Toast.LENGTH_LONG).show()
            }
            .addOnCompleteListener {
                segmenter.close()
                button.isEnabled = true
                button.text = "Deteksi Orang"
            }
        showMode(R.id.btnAuto)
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
            JellyStore.saveProject(this, projectId, projectName, photo, mask,
                seekViscosity.progress, seekIntensity.progress)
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
                val maxSide = 1600
                val scale = minOf(1f, maxSide.toFloat() / maxOf(source.width, source.height))
                val scaled = Bitmap.createScaledBitmap(source,
                    (source.width * scale).toInt().coerceAtLeast(1),
                    (source.height * scale).toInt().coerceAtLeast(1), true)
                maskCanvas.setPhoto(scaled)
                Toast.makeText(this, "Foto dimuat tanpa mengubah rasio aslinya.", Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
            Toast.makeText(this, "Gagal memuat foto.", Toast.LENGTH_SHORT).show()
        }
    }
}