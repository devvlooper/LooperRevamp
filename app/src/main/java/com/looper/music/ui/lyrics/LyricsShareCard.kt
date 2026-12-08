package com.looper.music.ui.lyrics

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.looper.music.ui.components.ArtworkBox
import java.io.File
import java.io.FileOutputStream

enum class ShareCardTheme(val label: String) {
    Gradient("Gradient"),
    Dark("Dark"),
    Accent("Accent"),
}

@Composable
fun LyricsShareCard(
    lines: List<String>,
    title: String,
    artist: String,
    artworkPath: String?,
    accentColor: Color,
    theme: ShareCardTheme = ShareCardTheme.Gradient,
    modifier: Modifier = Modifier,
) {
    val bgBrush = when (theme) {
        ShareCardTheme.Gradient -> Brush.linearGradient(
            listOf(accentColor.copy(alpha = 0.85f), Color(0xFF121318)),
        )
        ShareCardTheme.Dark -> Brush.verticalGradient(
            listOf(Color(0xFF141519), Color(0xFF09090B)),
        )
        ShareCardTheme.Accent -> Brush.verticalGradient(
            listOf(accentColor, accentColor.copy(alpha = 0.7f)),
        )
    }
    val textColor = if (theme == ShareCardTheme.Accent) Color.Black else Color.White

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(bgBrush)
            .padding(24.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkBox(
                    artPath = artworkPath,
                    contentDescription = title,
                    size = 48.dp,
                    cornerRadius = 10.dp,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = textColor,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = artist,
                        color = textColor.copy(alpha = 0.72f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                lines.forEach { line ->
                    Text(
                        text = line,
                        color = textColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 27.sp,
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Looper Music",
                color = textColor.copy(alpha = 0.55f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            )
        }
    }
}

object LyricsShareCardExporter {
    fun renderBitmap(
        lines: List<String>,
        title: String,
        artist: String,
        accentColor: Color,
        theme: ShareCardTheme,
    ): Bitmap {
        val width = 1080
        val padding = 84
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (theme == ShareCardTheme.Accent) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyText = lines.joinToString("\n\n")
        val layout = StaticLayout.Builder
            .obtain(bodyText, 0, bodyText.length, textPaint, width - padding * 2)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(12f, 1f)
            .build()

        val height = (padding * 2 + 160 + layout.height + 90).coerceAtLeast(640)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgColor = when (theme) {
            ShareCardTheme.Dark -> android.graphics.Color.rgb(18, 19, 24)
            ShareCardTheme.Accent -> accentColor.toArgb()
            ShareCardTheme.Gradient -> android.graphics.Color.rgb(24, 22, 34)
        }
        canvas.drawColor(bgColor)

        val fg = if (theme == ShareCardTheme.Accent) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fg
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fg
            alpha = 180
            textSize = 32f
        }
        canvas.drawText(title, padding.toFloat(), padding + 44f, titlePaint)
        canvas.drawText(artist, padding.toFloat(), padding + 90f, artistPaint)

        canvas.save()
        canvas.translate(padding.toFloat(), padding + 150f)
        layout.draw(canvas)
        canvas.restore()

        val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fg
            alpha = 140
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Looper Music", padding.toFloat(), height - padding + 16f, watermarkPaint)
        return bitmap
    }

    fun sharePng(context: Context, bitmap: Bitmap, title: String) {
        val dir = File(context.cacheDir, "shared_lyrics").apply { mkdirs() }
        val file = File(dir, "looper_lyrics_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Lyrics Card"))
    }

    fun saveToGallery(context: Context, bitmap: Bitmap, title: String): Boolean {
        val filename = "Looper_${title.replace(Regex("[^A-Za-z0-9]"), "_")}_${System.currentTimeMillis()}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Looper")
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return false
        return runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: return false
            true
        }.getOrDefault(false)
    }
}
