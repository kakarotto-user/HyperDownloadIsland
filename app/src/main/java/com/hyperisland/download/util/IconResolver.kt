package com.hyperisland.download.util

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import androidx.core.content.ContextCompat
import com.hyperisland.download.R

object IconResolver {
    private const val ICON_SIZE = 128

    fun resolveAppIcon(context: Context, packageName: String?): Bitmap? {
        if (packageName.isNullOrBlank()) return null
        return try {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            drawableToBitmap(drawable)
        } catch (_: Exception) {
            null
        }
    }

    fun resolveNotificationLargeIcon(context: Context, notification: Notification?): Bitmap? {
        if (notification == null) return null
        return try {
            val largeIcon: Icon? = notification.getLargeIcon()
            val drawable = largeIcon?.loadDrawable(context) ?: return null
            drawableToBitmap(drawable)
        } catch (_: Exception) {
            null
        }
    }

    fun resolveBestBitmap(
        context: Context,
        explicitBitmap: Bitmap?,
        targetPackage: String?,
        sourcePackage: String
    ): Bitmap {
        if (explicitBitmap != null && !explicitBitmap.isRecycled) {
            return scaleToSquare(explicitBitmap)
        }
        resolveAppIcon(context, targetPackage)?.let { return it }
        resolveAppIcon(context, sourcePackage)?.let { return it }
        val fallback = ContextCompat.getDrawable(context, R.drawable.ic_launcher_island)
        return if (fallback != null) drawableToBitmap(fallback)
        else Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
            return scaleToSquare(drawable.bitmap)
        }
        val bitmap = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    private fun scaleToSquare(src: Bitmap): Bitmap {
        if (src.width == ICON_SIZE && src.height == ICON_SIZE) return src
        return Bitmap.createScaledBitmap(src, ICON_SIZE, ICON_SIZE, true)
    }
}
