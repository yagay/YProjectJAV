package com.yagay.yprojectjav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

internal object CatalogueSpacing {
    val page = 12.dp
    val card = 8.dp
    val compact = 8.dp
    val compactGap = 4.dp
    val dialog = 16.dp
}

@Composable
internal fun CatalogueTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme(), content = content)
}

@Composable
internal fun CatalogueImage(url: String, title: String) {
    if (url.isBlank()) return
    val context = LocalContext.current
    val request = remember(url, context) {
        ImageRequest.Builder(context).data(url).crossfade(true).build()
    }
    var failed by remember(url) { mutableStateOf(false) }
    var loading by remember(url) { mutableStateOf(true) }
    val neutral = MaterialTheme.colorScheme.surfaceVariant
    Box(Modifier.fillMaxWidth().aspectRatio(1.45f).background(neutral), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = request,
            contentDescription = title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
            placeholder = ColorPainter(neutral),
            error = ColorPainter(neutral),
            onLoading = { loading = true; failed = false },
            onSuccess = { loading = false; failed = false },
            onError = { loading = false; failed = true }
        )
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        if (failed) Text("图片加载失败", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
