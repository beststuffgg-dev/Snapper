package com.snapper.app

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun PickerScreen(task: DailyTask, onBack: () -> Unit, onPicked: (Uri) -> Unit, onOpenCamera: () -> Unit) {
    val context = LocalContext.current
    val access = rememberPermission(
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES
        else Manifest.permission.READ_EXTERNAL_STORAGE
    )
    var photos by remember { mutableStateOf<List<Uri>?>(null) } // null while loading
    LaunchedEffect(access.granted) {
        if (access.granted) photos = withContext(Dispatchers.IO) { queryTodayPhotos(context) }
    }
    Scaffold(topBar = { BackTopBar("Choose a photo", onBack) }) { padding ->
        Column(Modifier.padding(padding).padding(18.dp)) {
            Text(task.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (task is DailyTask.ColorHunt) {
                TargetSwatch(task.argb, 36.dp, "Match this color", Modifier.padding(top = 12.dp))
            }
            Text(
                "Only photos taken today are shown.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val found = photos
                when {
                    !access.granted -> PermissionPrompt(
                        "Allow photo access to pick one of today's photos.", "Allow photo access", access
                    )
                    found == null -> CircularProgressIndicator()
                    found.isEmpty() -> Text(
                        "No photos from today yet. Take one with the camera.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> PhotoGrid(found, onPicked)
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = onOpenCamera, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Icon(Icons.Default.CameraAlt, null)
                Spacer(Modifier.width(8.dp))
                Text("Open camera")
            }
        }
    }
}

@Composable
private fun PhotoGrid(photos: List<Uri>, onPicked: (Uri) -> Unit) {
    LazyVerticalGrid(
        GridCells.Fixed(3),
        Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(photos, key = { _, uri -> uri.toString() }) { index, uri ->
            AsyncImage(
                uri,
                "Photo ${index + 1} from today",
                Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).clickable { onPicked(uri) },
                contentScale = ContentScale.Crop
            )
        }
    }
}
