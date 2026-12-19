package com.jellywall.app

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.util.UUID

class MainActivity : AppCompatActivity() {
    private lateinit var projectList: LinearLayout
    private lateinit var emptyState: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        projectList = findViewById(R.id.projectList)
        emptyState = findViewById(R.id.tvEmpty)
        findViewById<FloatingActionButton>(R.id.fabAdd).setOnClickListener { showCreateWallpaperDialog() }
        findViewById<Button>(R.id.btnAbout).setOnClickListener { startActivity(Intent(this, AboutActivity::class.java)) }
        renderProjects()
    }

    override fun onResume() { super.onResume(); if (::projectList.isInitialized) renderProjects() }

    private fun renderProjects() {
        projectList.removeAllViews()
        val projects = JellyStore.getProjects(this)
        emptyState.visibility = if (projects.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
        projects.forEach { project ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(18, 16, 18, 16)
                setBackgroundResource(R.drawable.project_card_bg)
                val title = TextView(this@MainActivity).apply {
                    text = project.name
                    textSize = 17f
                    setTextColor(getColor(R.color.jelly_text))
                    setTypeface(null, android.graphics.Typeface.BOLD)
                }
                val subtitle = TextView(this@MainActivity).apply {
                    text = "Project wallpaper • Ketuk untuk melanjutkan"
                    textSize = 12f
                    setTextColor(getColor(R.color.jelly_text_muted))
                    setPadding(0, 5, 0, 0)
                }
                addView(title); addView(subtitle)
            }
            card.setOnClickListener {
                startActivity(Intent(this, EditorActivity::class.java)
                    .putExtra("PROJECT_ID", project.id).putExtra("WALLPAPER_NAME", project.name))
            }
            val params = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 12 }
            projectList.addView(card, params)
        }
    }

    private fun showCreateWallpaperDialog() {
        val input = android.widget.EditText(this).apply { hint = getString(R.string.hint_wallpaper_name) }
        AlertDialog.Builder(this).setTitle(getString(R.string.btn_add_wallpaper)).setView(input)
            .setPositiveButton("Lanjut") { _, _ ->
                val name = input.text.toString().trim().ifEmpty { "Wallpaper Baru" }
                startActivity(Intent(this, EditorActivity::class.java)
                    .putExtra("PROJECT_ID", UUID.randomUUID().toString()).putExtra("WALLPAPER_NAME", name))
            }.setNegativeButton("Batal", null).show()
    }
}
