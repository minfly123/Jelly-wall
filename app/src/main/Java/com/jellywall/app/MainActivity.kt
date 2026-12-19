package com.jellywall.app

import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.floatingactionbutton.FloatingActionButton

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<FloatingActionButton>(R.id.fabAdd).setOnClickListener {
            showCreateWallpaperDialog()
        }
    }

    private fun showCreateWallpaperDialog() {
        val input = EditText(this).apply {
            hint = getString(R.string.hint_wallpaper_name)
        }

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.btn_add_wallpaper))
            .setView(input)
            .setPositiveButton("Lanjut") { _, _ ->
                val name = input.text.toString().trim().ifEmpty { "Wallpaper Baru" }
                val intent = Intent(this, EditorActivity::class.java).apply {
                    putExtra("WALLPAPER_NAME", name)
                }
                startActivity(intent)
            }
            .setNegativeButton("Batal", null)
            .show()
    }
}
