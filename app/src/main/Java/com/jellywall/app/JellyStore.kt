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

    // Blur only the selected pixels in the background so the original object is not drawn twice.
    fun createCleanBackground(photo: Bitmap, mask: Bitmap): Bitmap {
        val scaledMask = if (mask.width == photo.width && mask.height == photo.height) mask
            else Bitmap.createScaledBitmap(mask, photo.width, photo.height, true)
        val smallW = (photo.width / 18).coerceAtLeast(1)
        val smallH = (photo.height / 18).coerceAtLeast(1)
        val tiny = Bitmap.createScaledBitmap(photo, smallW, smallH, true)
        val blurred = Bitmap.createScaledBitmap(tiny, photo.width, photo.height, true)
        val maskedBlur = Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(maskedBlur)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawBitmap(blurred, 0f, 0f, p)
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        c.drawBitmap(scaledMask, 0f, 0f, p)
        p.xfermode = null
        val output = photo.copy(Bitmap.Config.ARGB_8888, true)
        Canvas(output).drawBitmap(maskedBlur, 0f, 0f, null)
        if (tiny !== photo && !tiny.isRecycled) tiny.recycle()
        if (blurred !== tiny && !blurred.isRecycled) blurred.recycle()
        return output
    }
}
