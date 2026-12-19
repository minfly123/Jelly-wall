package com.jellywall.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class AboutActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)
        findViewById<TextView>(R.id.tvVersion).text = "Versi " + packageManager.getPackageInfo(packageName, 0).versionName
        findViewById<Button>(R.id.btnBugReport).setOnClickListener {
            val uri = Uri.parse("https://wa.me/6285129853168?text=" + Uri.encode("Halo tim Jellywall, saya ingin melaporkan bug: "))
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        }
        findViewById<Button>(R.id.btnJoinChannel).setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://whatsapp.com/channel/0029VbDlzlq2phHNpX6Suo24")))
        }
    }
}
