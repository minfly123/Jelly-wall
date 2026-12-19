package com.jellywall.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

data class JellyProject(val id: String, val name: String, val updatedAt: Long)

object JellyStore {
    private const val PREF_NAME = "jellywall_prefs"
    private const val KEY_PROJECTS = "projects"
    private const val KEY_ACTIVE = "active_project"
    private const val KEY_VISCOSITY = "viscosity"
    private const val KEY_INTENSITY = "intensity"

    private fun projectDir(context: Context, id: String) = File(context.filesDir, "projects/$id")

    fun saveProject(context: Context, id: String, name: String, photo: Bitmap, mask: Bitmap,
                    viscosity: Int, intensity: Int) {
        val dir = projectDir(context, id)
        dir.mkdirs()
        FileOutputStream(File(dir, "photo.jpg")).use { photo.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        FileOutputStream(File(dir, "mask.png")).use { mask.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val array = try { JSONArray(prefs.getString(KEY_PROJECTS, "[]")) } catch (_: Exception) { JSONArray() }
        val next = JSONArray()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            if (item.optString("id") != id) next.put(item)
        }
        next.put(JSONObject().put("id", id).put("name", name).put("updatedAt", System.currentTimeMillis()))
        prefs.edit().putString(KEY_PROJECTS, next.toString()).putString(KEY_ACTIVE, id)
            .putInt("viscosity_$id", viscosity).putInt("intensity_$id", intensity)
            .putInt(KEY_VISCOSITY, viscosity).putInt(KEY_INTENSITY, intensity).apply()
    }

    fun getProjects(context: Context): List<JellyProject> {
        val array = try {
            JSONArray(context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_PROJECTS, "[]"))
        } catch (_: Exception) { JSONArray() }
        return (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            JellyProject(item.optString("id"), item.optString("name", "Wallpaper"), item.optLong("updatedAt"))
        }.sortedByDescending { it.updatedAt }
    }

    fun loadPhoto(context: Context, id: String): Bitmap? =
        File(projectDir(context, id), "photo.jpg").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) }

    fun loadMask(context: Context, id: String): Bitmap? =
        File(projectDir(context, id), "mask.png").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) }

    fun getViscosity(context: Context, id: String): Int =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getInt("viscosity_$id", 60)

    fun getIntensity(context: Context, id: String): Int =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getInt("intensity_$id", 55)

    fun setActiveProject(context: Context, id: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putString(KEY_ACTIVE, id).apply()
    }

    fun getActiveProject(context: Context): String? =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_ACTIVE, null)

    fun loadActivePhoto(context: Context): Bitmap? = getActiveProject(context)?.let { loadPhoto(context, it) }
    fun loadActiveMask(context: Context): Bitmap? = getActiveProject(context)?.let { loadMask(context, it) }
    fun getViscosity(context: Context): Int = getActiveProject(context)?.let { getViscosity(context, it) } ?: 60
    fun getIntensity(context: Context): Int = getActiveProject(context)?.let { getIntensity(context, it) } ?: 55

    fun createJellyLayer(photo: Bitmap, mask: Bitmap): Bitmap {
        val scaled = if (mask.width == photo.width && mask.height == photo.height) mask
            else Bitmap.createScaledBitmap(mask, photo.width, photo.height, true)
        val result = Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(photo, 0f, 0f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        paint.xfermode = null
        return result
    }

    // Fill the selected foreground hole from surrounding pixels before moving the cutout.
    // This prevents the original object from remaining visible as a second, stationary copy.
    fun createCleanBackground(photo: Bitmap, mask: Bitmap): Bitmap {
        val w = photo.width
        val h = photo.height
        val scaledMask = if (mask.width == w && mask.height == h) mask
            else Bitmap.createScaledBitmap(mask, w, h, true)
        val pixels = IntArray(w * h)
        val maskPixels = IntArray(w * h)
        photo.getPixels(pixels, 0, w, 0, 0, w, h)
        scaledMask.getPixels(maskPixels, 0, w, 0, 0, w, h)
        val selected = BooleanArray(w * h) { (maskPixels[it] ushr 24) > 24 }
        val filled = BooleanArray(w * h) { !selected[it] }
        val queue = java.util.ArrayDeque<Int>()
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                if (!selected[i]) continue
                if ((x > 0 && filled[i - 1]) || (x < w - 1 && filled[i + 1]) ||
                    (y > 0 && filled[i - w]) || (y < h - 1 && filled[i + w])) {
                    queue.add(i)
                }
            }
        }
        while (queue.isNotEmpty()) {
            val i = queue.removeFirst()
            if (filled[i]) continue
            val x = i % w
            val y = i / w
            var a = 0; var r = 0; var g = 0; var b = 0; var count = 0
            fun addNeighbor(n: Int) {
                if (filled[n]) {
                    val c = pixels[n]
                    a += (c ushr 24) and 255
                    r += (c shr 16) and 255
                    g += (c shr 8) and 255
                    b += c and 255
                    count++
                }
            }
            if (x > 0) addNeighbor(i - 1)
            if (x < w - 1) addNeighbor(i + 1)
            if (y > 0) addNeighbor(i - w)
            if (y < h - 1) addNeighbor(i + w)
            if (count == 0) continue
            pixels[i] = android.graphics.Color.argb(a / count, r / count, g / count, b / count)
            filled[i] = true
            if (x > 0 && selected[i - 1] && !filled[i - 1]) queue.add(i - 1)
            if (x < w - 1 && selected[i + 1] && !filled[i + 1]) queue.add(i + 1)
            if (y > 0 && selected[i - w] && !filled[i - w]) queue.add(i - w)
            if (y < h - 1 && selected[i + w] && !filled[i + w]) queue.add(i + w)
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            it.setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }
}
