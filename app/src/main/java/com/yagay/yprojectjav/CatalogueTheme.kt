package com.yagay.yprojectjav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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

private val Light = lightColorScheme(
    primary=Color(0xFF38694F),onPrimary=Color.White,primaryContainer=Color(0xFFC4E9D0),onPrimaryContainer=Color(0xFF143D29),
    secondary=Color(0xFF53675B),onSecondary=Color.White,secondaryContainer=Color(0xFFD7E7DC),onSecondaryContainer=Color(0xFF182C22),
    background=Color(0xFFF5F7F5),onBackground=Color(0xFF182820),surface=Color(0xFFF9FBF9),onSurface=Color(0xFF182820),
    surfaceContainer=Color(0xFFEAEFEA),surfaceContainerHigh=Color(0xFFE3EAE4),surfaceVariant=Color(0xFFE0E8E2),onSurfaceVariant=Color(0xFF414C44),
    outline=Color(0xFF727E75),outlineVariant=Color(0xFFC1CCC4))
private val Dark = darkColorScheme(
    primary=Color(0xFFA4D3B4),onPrimary=Color(0xFF133C28),primaryContainer=Color(0xFF2C513D),onPrimaryContainer=Color(0xFFC4E9D0),
    secondary=Color(0xFFBACFC0),onSecondary=Color(0xFF24382C),secondaryContainer=Color(0xFF354B3D),onSecondaryContainer=Color(0xFFD7E7DC),
    background=Color(0xFF111714),onBackground=Color(0xFFE0E9E2),surface=Color(0xFF151B17),onSurface=Color(0xFFE0E9E2),
    surfaceContainer=Color(0xFF202A23),surfaceContainerHigh=Color(0xFF2B352E),surfaceVariant=Color(0xFF344039),onSurfaceVariant=Color(0xFFC0CCC3),
    outline=Color(0xFF8B988F),outlineVariant=Color(0xFF455248))
private val CatalogueShapes=Shapes(small=RoundedCornerShape(8.dp),medium=RoundedCornerShape(12.dp),large=RoundedCornerShape(20.dp),extraLarge=RoundedCornerShape(24.dp))
private val CatalogueTypography=Typography(
    titleLarge=TextStyle(fontSize=20.sp,lineHeight=28.sp,fontWeight=FontWeight.Medium),
    titleMedium=TextStyle(fontSize=16.sp,lineHeight=24.sp,fontWeight=FontWeight.Medium),
    titleSmall=TextStyle(fontSize=14.sp,lineHeight=20.sp,fontWeight=FontWeight.Medium),
    bodyMedium=TextStyle(fontSize=14.sp,lineHeight=21.sp),
    bodySmall=TextStyle(fontSize=12.sp,lineHeight=18.sp))

@Composable
internal fun CatalogueTheme(dark:Boolean,dynamic:Boolean=false,content:@Composable ()->Unit) {
    val context=LocalContext.current
    val colors=if(dynamic&&android.os.Build.VERSION.SDK_INT>=31){
        if(dark)dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }else if(dark)Dark else Light
    MaterialTheme(colorScheme=colors,shapes=CatalogueShapes,typography=CatalogueTypography,content=content)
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
