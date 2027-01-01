package com.hyperisland.download.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface

object ProgressArtRenderer {

    private const val SIZE = 256

    fun render(percent: Int, accentColor: Int, isIndeterminate: Boolean): Bitmap {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Dark background circle
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#121218")
            style = Paint.Style.FILL
        }
        canvas.drawColor(Color.parseColor("#121218"))
        canvas.drawCircle(SIZE / 2f, SIZE / 2f, SIZE / 2f, bgPaint)

        val strokeWidth = 22f
        val padding = 24f
        val rect = RectF(padding, padding, SIZE - padding, SIZE - padding)

        // Track ring
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B2B36")
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
        }
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)

        // Progress arc
        val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = Paint.Cap.ROUND
        }

        val sweep = if (isIndeterminate || percent < 0) 90f else (percent.coerceIn(0, 100) * 3.6f)
        canvas.drawArc(rect, -90f, sweep, false, progressPaint)

        // Center percentage text
        val label = if (isIndeterminate || percent < 0) "..." else "$percent%"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (percent >= 100) 56f else 66f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val textY = (SIZE / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
        canvas.drawText(label, SIZE / 2f, textY, textPaint)

        return bitmap
    }
}
