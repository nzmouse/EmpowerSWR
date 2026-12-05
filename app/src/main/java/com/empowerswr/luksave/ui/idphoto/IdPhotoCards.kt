package com.empowerswr.luksave.ui.idphoto

import android.content.Context
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.empowerswr.luksave.network.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

private val TickGreen = Color(0xFF2E7D32)
private val AmberBg = Color(0xFFFF8F00)
private val AmberText = Color(0xFFBF360C)

/** Home / Profile prompt when the worker has not yet sent an ID photo. */
@Composable
fun IdPhotoPromptCard(onTake: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(IdPhotoCopy.TITLE_BI, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                IdPhotoCopy.HOME_HINT_BI,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = onTake, modifier = Modifier.fillMaxWidth()) {
                Text(IdPhotoCopy.HOME_CTA)
            }
        }
    }
}

/** Profile thumbnail of the latest PHOTO.jpg, with a compatibility badge and a retake action. */
@Composable
fun IdPhotoProfileCard(
    file: FileItem,
    context: Context,
    onRetake: () -> Unit,
    modifier: Modifier = Modifier
) {
    var check by remember(file.name, file.etag, file.modified, file.url) {
        mutableStateOf(IdPhotoCheckCache.get(context, file))
    }
    var checking by remember(file.name, file.etag, file.url) { mutableStateOf(check == null) }

    LaunchedEffect(file.name, file.etag, file.modified, file.url) {
        val cached = IdPhotoCheckCache.get(context, file)
        if (cached != null) {
            check = cached
            checking = false
            return@LaunchedEffect
        }
        checking = true
        val result = withContext(Dispatchers.IO) {
            runCatching { IdPhotoAnalyse.evaluateDownloadedPhoto(context, file) }
                .onFailure { Timber.e(it, "ID photo compatibility check failed") }
                .getOrNull()
        }
        if (result != null) check = result
        checking = false
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(IdPhotoCopy.TITLE_BI, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            Box(contentAlignment = Alignment.BottomEnd) {
                AsyncImage(
                    model = file.url,
                    contentDescription = IdPhotoCopy.TITLE_BI,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(150.dp)
                        .height(200.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        .clickable(enabled = check?.compatible != true, onClick = onRetake)
                )
                when {
                    checking -> {
                        Surface(
                            modifier = Modifier.padding(6.dp).size(32.dp),
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.9f),
                            shadowElevation = 2.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            }
                        }
                    }
                    check?.compatible == true -> {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = IdPhotoCopy.COMPATIBLE_BI,
                            tint = TickGreen,
                            modifier = Modifier.padding(4.dp).size(36.dp)
                        )
                    }
                    check != null -> {
                        Surface(
                            onClick = onRetake,
                            shape = RoundedCornerShape(16.dp),
                            color = AmberBg,
                            modifier = Modifier.padding(6.dp),
                            shadowElevation = 2.dp
                        ) {
                            Row(
                                Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    IdPhotoCopy.CHECK_PHOTO_BI,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
            if (check?.compatible == false && check!!.hintsBi.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                check!!.hintsBi.take(4).forEach { hint ->
                    Text(
                        hint,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = AmberText,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onRetake, modifier = Modifier.fillMaxWidth()) {
                Text(IdPhotoCopy.RETAKE_UPDATE_BI)
            }
        }
    }
}
