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

class EditorActivity : AppCompatActivity() {

    private lateinit var maskCanvas: MaskDrawingView
    private lateinit var seekBrushSize: SeekBar
    private lateinit var seekViscosity: SeekBar
    private lateinit var seekIntensity: SeekBar
    private lateinit var btnBrush: Button
    private lateinit var btnEraser: Button

    private val pickImageLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let { loadSelectedImage(it) }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_editor)

        val wallpaperName = intent.getStringExtra("WALLPAPER_NAME") ?: "Wallpaper Baru"
        findViewById<TextView>(R.id.tvProjectName).text = wallpaperName

        maskCanvas = findViewById(R.id.maskCanvas)
        seekBrushSize = findViewById(R.id.seekBrushSize)
        seekViscosity = findViewById(R.id.seekViscosity)
        seekIntensity = findViewById(R.id.seekIntensity)
        btnBrush = findViewById(R.id.btnBrush)
        btnEraser = findViewById(R.id.btnEraser)

        findViewById<Button>(R.id.btnPickPhoto).setOnClickListener {
            pickImageLauncher.launch("image/*")
        }

        btnBrush.setOnClickListener {
            maskCanvas.setBrushMode(false)
            btnBrush.setBackgroundColor(ContextCompat.getColor(this, R.color.jelly_accent))
            btnEraser.setBackgroundColor(ContextCompat.getColor(this, R.color.jelly_surface))
        }

        btnEraser.setOnClickListener {
            maskCanvas.setBrushMode(true)
            btnEraser.setBackgroundColor(ContextCompat.getColor(this, R.color.jelly_accent))
            btnBrush.setBackgroundColor(ContextCompat.getColor(this, R.color.jelly_surface))
        }

        seekBrushSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                maskCanvas.setBrushSize(progress.toFloat().coerceAtLeast(8f))
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        findViewById<Button>(R.id.btnPreview).setOnClickListener {
            val photo = maskCanvas.getPhotoBitmap()
            val mask = maskCanvas.getMaskBitmap()
            if (photo == null || mask == null) {
                Toast.makeText(this, "Pilih foto dari galeri dulu.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            JellyStore.savePhoto(this, photo)
            JellyStore.saveMask(this, mask)
            JellyStore.saveSettings(this, seekViscosity.progress, seekIntensity.progress)

            startActivity(Intent(this, PreviewActivity::class.java))
        }
    }

    private fun loadSelectedImage(uri: Uri) {
        try {
            contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream)
                if (bmp != null) {
                    val scaled = Bitmap.createScaledBitmap(bmp, 720, 1280, true)
                    maskCanvas.setPhoto(scaled)
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal memuat foto", Toast.LENGTH_SHORT).show()
        }
    }
}
