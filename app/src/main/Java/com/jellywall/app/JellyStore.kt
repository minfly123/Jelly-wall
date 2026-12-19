package com.jellywall.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream

object JellyStore {
    private const val PREF_NAME = "jellywall_prefs"
    private const val KEY_VISCOSITY = "viscosity"
    private const val KEY_INTENSITY = "intensity"
    private const val PHOTO_FILE = "jelly_photo.jpg"
    private const val MASK_FILE = "jelly_mask.png"

    fun saveSettings(context: Context, viscosity: Int, intensity: Int) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_VISCOSITY, viscosity)
            .putInt(KEY_INTENSITY, intensity)
            .apply()
    }

    fun getViscosity(context: Context): Int =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_VISCOSITY, 60)

    fun getIntensity(context: Context): Int =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_INTENSITY, 55)

    fun savePhoto(context: Context, bitmap: Bitmap) {
        FileOutputStream(File(context.filesDir, PHOTO_FILE)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
    }

    fun saveMask(context: Context, bitmap: Bitmap) {
        FileOutputStream(File(context.filesDir, MASK_FILE)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    fun loadPhoto(context: Context): Bitmap? {
        val file = File(context.filesDir, PHOTO_FILE)
        return if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
    }

    fun loadMask(context: Context): Bitmap? {
        val file = File(context.filesDir, MASK_FILE)
        return if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
    }
}
