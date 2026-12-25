package com.nexus.connect.ui

import android.os.Build
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.nexus.connect.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun EngineArtwork(
    app: AppContainer,
    artPath: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    contentDescription: String? = "Game artwork",
    blurred: Boolean = false
) {
    val session by app.connectionManager.session.collectAsStateWithLifecycle()
    val activeSession = session
    val bitmapState = produceState<Bitmap?>(
        initialValue = null,
        artPath,
        activeSession?.endpoint?.baseUrl,
        activeSession?.endpoint?.token
    ) {
        value = if (artPath.isNullOrBlank() || activeSession == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                app.api.getImageBytes(activeSession.endpoint, artPath)?.let { bytes ->
                    decodeArtwork(bytes, blurred && Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
                }
            }
        }
    }

    val bitmap = bitmapState.value
    if (bitmap == null) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(14.dp))
                .background(NexusSurfaceHigh),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.material3.Icon(
                imageVector = NexusIcons.SportsEsports,
                contentDescription = null,
                tint = NexusMuted,
                modifier = Modifier.fillMaxSize(0.35f)
            )
        }
    } else {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    }
}

private fun decodeArtwork(bytes: ByteArray, makeSoft: Boolean): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val largestDimension = maxOf(bounds.outWidth, bounds.outHeight)
        val sample = maxOf(1, (largestDimension + 1023) / 1024)
        val bitmap = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
        ) ?: return null
        if (!makeSoft) bitmap
        else {
            val small = Bitmap.createScaledBitmap(bitmap, maxOf(1, bitmap.width / 8), maxOf(1, bitmap.height / 8), true)
            Bitmap.createScaledBitmap(small, bitmap.width, bitmap.height, true)
        }
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: RuntimeException) {
        null
    }
}
