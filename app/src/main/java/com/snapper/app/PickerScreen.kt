package com.snapper.app

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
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
    Scaffold(
        topBar = { BackTopBar("Choose a photo", onBack) },
        bottomBar = {
            CameraButton("Open camera", onOpenCamera, Modifier.navigationBarsPadding().padding(16.dp, 12.dp))
        }
    ) { padding ->
        // One scrolling grid: in a short window or with large text, the header scrolls away
        // instead of squeezing the photos.
        LazyVerticalGrid(
            GridCells.Adaptive(104.dp),
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            fullWidth { Header(task) }
            val found = photos
            when {
                !access.granted -> fullWidth {
                    PermissionPrompt(
                        "Allow photo access to pick one of today's photos.", "Allow photo access", access,
                        Modifier.fillMaxWidth()
                    )
                }
                found == null -> fullWidth {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                found.isEmpty() -> fullWidth {
                    Text(
                        "No photos from today yet. Take one with the camera.",
                        Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> itemsIndexed(found, key = { _, uri -> uri.toString() }) { index, uri ->
                    AsyncImage(
                        uri,
                        "Photo ${index + 1} from today",
                        Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.medium).clickable { onPicked(uri) },
                        contentScale = ContentScale.Crop
                    )
                }
            }
        }
    }
}

private fun LazyGridScope.fullWidth(content: @Composable () -> Unit) =
    item(span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun Header(task: DailyTask) = Column {
    Text(task.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    if (task is DailyTask.ColorHunt) {
        TargetSwatch(task.argb, 36.dp, "Match this color", Modifier.padding(top = 12.dp))
    }
    Text(
        "Only photos taken today are shown.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp)
    )
}
