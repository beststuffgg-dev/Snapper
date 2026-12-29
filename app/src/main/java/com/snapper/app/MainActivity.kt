package com.snapper.app

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.content.pm.PackageManager
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.app.ActivityCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import androidx.glance.appwidget.updateAll
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.location.LocationServices
import org.maplibre.android.MapLibre
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import org.maplibre.android.style.layers.HeatmapLayer
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.sources.GeoJsonSource
import org.json.JSONArray
import org.json.JSONObject

internal data class DailyTask(val title: String, val subtitle: String, val color: Color? = null, val label: String? = null, val colorName: String? = null, val targetArgb: Int? = null)
private data class PhotoEntry(val uri: Uri, val task: String, val score: Int, val date: String, val latitude: Double? = null, val longitude: Double? = null, val favourite: Boolean = false)

enum class Screen { HOME, PICKER, CAMERA, EDITOR, HISTORY, FAVOURITES, MAP, SETTINGS }

enum class SnapperTheme { GOOGLE, APPLE, FRUTIGER_AERO, CYBERPUNK, BRUTALIST, PAINTING, PAPER, BLUEPRINT }

data class EditState(val saturation: Float = 1f, val contrast: Float = 1f, val brightness: Float = 0f, val blurLines: List<Pair<Offset, Offset>> = emptyList())

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 42)
        }
        setContent { SnapperApp() }
    }
}

@Composable fun SnapperApp() {
    val context = LocalContext.current
    var screen by remember { mutableStateOf(Screen.HOME) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var entries by remember { mutableStateOf(loadEntries(context)) }
    var theme by remember { mutableStateOf(loadTheme(context)) }
    val task = remember { taskForToday() }
    SnapperTheme(theme) {
        Surface(Modifier.fillMaxSize()) {
            AnimatedContent(screen, label = "screen") { s ->
                when (s) {
                    Screen.HOME -> Home(task, entries, onTask = { screen = Screen.PICKER }, onHistory = { screen = Screen.HISTORY }, onFavourites = { screen = Screen.FAVOURITES }, onMap = { screen = Screen.MAP }, onSettings = { screen = Screen.SETTINGS })
                    Screen.PICKER -> PhotoPicker(task, onBack = { screen = Screen.HOME }, onPicked = { selectedUri = it; screen = Screen.EDITOR }, onOpenCamera = { screen = Screen.CAMERA })
                    Screen.CAMERA -> CameraCapture(onBack = { screen = Screen.PICKER }, onCaptured = { selectedUri = it; screen = Screen.EDITOR })
                    Screen.EDITOR -> Editor(selectedUri, task, onBack = { screen = Screen.PICKER }, onDone = { uri, score ->
                        val location = selectedUri?.let { photoLocation(context, it) } ?: currentLocation(context)
                        entries = listOf(PhotoEntry(uri, task.title, score, todayKey(), location?.first, location?.second)) + entries
                        saveEntries(context, entries); saveWidgetState(context, task, uri, score); screen = Screen.HOME
                        kotlinx.coroutines.MainScope().launch { SnapperWidget().updateAll(context) }
                    })
                    Screen.HISTORY -> History(entries, onBack = { screen = Screen.HOME }, onToggleFavourite = { uri -> entries = entries.map { if (it.uri == uri) it.copy(favourite = !it.favourite) else it }; saveEntries(context, entries) })
                    Screen.FAVOURITES -> Favourites(entries.filter { it.favourite }, onBack = { screen = Screen.HOME }, onToggleFavourite = { uri -> entries = entries.map { if (it.uri == uri) it.copy(favourite = !it.favourite) else it }; saveEntries(context, entries) })
                    Screen.MAP -> MapSection(entries, onBack = { screen = Screen.HOME })
                    Screen.SETTINGS -> Settings(theme, onTheme = { theme = it; saveTheme(context, it) }, onBack = { screen = Screen.HOME })
                }
            }
        }
    }
}

@Composable private fun SnapperTheme(theme: SnapperTheme, content: @Composable () -> Unit) {
    val scheme = when (theme) {
        SnapperTheme.GOOGLE -> lightColorScheme(primary = Color(0xFF1A73E8), secondary = Color(0xFF7C4DFF), surface = Color(0xFFF8F9FA))
        SnapperTheme.APPLE -> lightColorScheme(primary = Color(0xFF007AFF), secondary = Color(0xFF5856D6), surface = Color(0xFFF2F2F7))
        SnapperTheme.FRUTIGER_AERO -> lightColorScheme(primary = Color(0xFF0087C8), secondary = Color(0xFF4CC9F0), tertiary = Color(0xFF67D35B), surface = Color(0xFFEAF8FF))
        SnapperTheme.CYBERPUNK -> darkColorScheme(primary = Color(0xFFFF2BD6), secondary = Color(0xFF00E5FF), tertiary = Color(0xFFB8FF00), background = Color(0xFF08090F), surface = Color(0xFF10121C))
        SnapperTheme.BRUTALIST -> lightColorScheme(primary = Color.Black, onPrimary = Color.White, secondary = Color(0xFFFFE500), surface = Color.White, background = Color(0xFFF4F4F0))
        SnapperTheme.PAINTING -> lightColorScheme(primary = Color(0xFF8E4B3A), secondary = Color(0xFF5B6E5D), tertiary = Color(0xFFC59B62), surface = Color(0xFFF2E8D8))
        SnapperTheme.PAPER -> lightColorScheme(primary = Color(0xFF4B4B45), secondary = Color(0xFF7D6B52), surface = Color(0xFFF7F1E3), background = Color(0xFFF7F1E3))
        SnapperTheme.BLUEPRINT -> darkColorScheme(primary = Color(0xFF7DD3FC), secondary = Color(0xFF38BDF8), background = Color(0xFF073B63), surface = Color(0xFF084A78))
    }
    MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
}

@Composable private fun Home(task: DailyTask, entries: List<PhotoEntry>, onTask: () -> Unit, onHistory: () -> Unit, onFavourites: () -> Unit, onMap: () -> Unit, onSettings: () -> Unit) {
    Scaffold(topBar = { TopAppBar(title = { Text("Snapper", fontWeight = FontWeight.SemiBold) }, actions = {
        IconButton(onClick = onFavourites) { Icon(Icons.Default.FavoriteBorder, "Favourites") }
        IconButton(onClick = onMap) { Icon(Icons.Default.Map, "Map") }
        IconButton(onClick = onHistory) { Icon(Icons.Default.History, "Past photos") }
        IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Settings") }
    }) }) { p ->
        Column(Modifier.padding(p).padding(horizontal = 18.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Spacer(Modifier.height(6.dp)); Text("Today", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Card(Modifier.fillMaxWidth().weight(1f).clickable { onTask() }, shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(28.dp).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Icon(Icons.Default.Today, null); Text("DAILY CHALLENGE", style = MaterialTheme.typography.labelMedium) }
                    Column { Text(task.title, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold); Spacer(Modifier.height(8.dp)); Text(task.subtitle, style = MaterialTheme.typography.bodyLarge)
                        task.color?.let { target -> Spacer(Modifier.height(18.dp)); Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(48.dp).clip(CircleShape).background(target).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)); Spacer(Modifier.width(12.dp)); Text("Target color", style = MaterialTheme.typography.labelLarge) } }
                    }
                    Button(onClick = onTask, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) { Icon(Icons.Default.CameraAlt, null); Spacer(Modifier.width(8.dp)); Text("Take today's photo") }
                }
            }
            Text("Recent", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (entries.isEmpty()) Text("Your last two photos will appear here.", color=MaterialTheme.colorScheme.onSurfaceVariant, modifier=Modifier.padding(bottom=24.dp))
            else LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp), modifier=Modifier.fillMaxWidth().padding(bottom=18.dp)) { items(entries.take(2)) { e -> Box(Modifier.size(132.dp).clip(RoundedCornerShape(18.dp))) { AsyncImage(e.uri,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop); Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(45.dp).background(Color.Black.copy(alpha=.45f))); Text("${e.score}/100",color=Color.White,modifier=Modifier.align(Alignment.BottomStart).padding(10.dp),fontWeight=FontWeight.Bold) } } }
        }
    }
}

@Composable private fun PhotoPicker(task: DailyTask, onBack: () -> Unit, onPicked: (Uri) -> Unit, onOpenCamera: () -> Unit) {
    val context = LocalContext.current
    val today = remember { queryTodayPhotos(context) }
    Scaffold(topBar = { TopAppBar(title = { Text("Choose a photo") }, navigationIcon = { IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,null)} }) }) { p ->
        Column(Modifier.padding(p).padding(18.dp)) {
            Text(task.title, style=MaterialTheme.typography.headlineSmall, fontWeight=FontWeight.Bold)
            task.color?.let { target ->
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(target).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape))
                    Spacer(Modifier.width(10.dp))
                    Text("Match this color", style=MaterialTheme.typography.labelLarge)
                }
            }
            Text("Only photos taken today are shown.", color=MaterialTheme.colorScheme.onSurfaceVariant, modifier=Modifier.padding(vertical=8.dp))
            LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp)) { items(today.chunked(3)) { row -> Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) { row.forEach { uri -> AsyncImage(uri,null,Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(16.dp)).clickable{onPicked(uri)},contentScale=ContentScale.Crop) }; repeat(3-row.size){Spacer(Modifier.weight(1f).aspectRatio(1f))} } } }
            Spacer(Modifier.height(12.dp))
            Button(onClick=onOpenCamera, modifier=Modifier.fillMaxWidth(), shape=RoundedCornerShape(18.dp)){Icon(Icons.Default.CameraAlt,null);Spacer(Modifier.width(8.dp));Text("Open camera")}
        }
    }
}

@Composable private fun Editor(uri: Uri?, task: DailyTask, onBack: () -> Unit, onDone: (Uri, Int) -> Unit) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(EditState()) }
    var score by remember { mutableStateOf<Int?>(null) }
    var cropSquare by remember { mutableStateOf(false) }
    var blurStart by remember { mutableStateOf<Offset?>(null) }
    var blurLines by remember { mutableStateOf<List<Pair<Offset,Offset>>>(emptyList()) }
    Scaffold(topBar={TopAppBar(title={Text("Edit")},navigationIcon={IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,null)}},actions={TextButton(onClick={ if(uri!=null) {
                            kotlinx.coroutines.MainScope().launch {
                                val s = judgePhoto(context, uri, task) // always judge the original/cropped source before edits
                                score = s
                                val finalUri = saveEditedPhoto(context, uri, state, cropSquare)
                                onDone(finalUri, s)
                            }
                        } }){Text("Done",fontWeight=FontWeight.Bold)}})}) { p ->
        Column(Modifier.padding(p).fillMaxSize()) {
            Box(Modifier.fillMaxWidth().weight(1f).padding(12.dp).clip(RoundedCornerShape(22.dp)).background(Color.Black)) {
                if(uri!=null) AsyncImage(uri,null,Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
                if(blurLines.isNotEmpty()) Canvas(Modifier.fillMaxSize()){blurLines.forEach{drawLine(Color.White.copy(alpha=.8f),it.first,it.second,strokeWidth=16f,cap=androidx.compose.ui.graphics.StrokeCap.Round)}}
                if(score!=null) Surface(Modifier.align(Alignment.TopEnd).padding(12.dp),shape=CircleShape,tonalElevation=6.dp){Text("$score",Modifier.padding(horizontal=14.dp,vertical=8.dp),fontWeight=FontWeight.Bold)}
                Box(Modifier.matchParentSize().pointerInput(Unit){detectDragGestures(onDragStart={blurStart=it},onDragEnd={blurStart=null}){change,_ -> val st=blurStart; if(st!=null){blurLines=blurLines+Pair(st,change.position);blurStart=change.position;change.consume()}}})
            }
            Text("Adjust",Modifier.padding(horizontal=18.dp),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
            LazyRow(Modifier.padding(12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                item{FilterChip("Original",state.saturation==1f&&state.contrast==1f&&state.brightness==0f){state=EditState()}}
                item{FilterChip("Mono",state.saturation==0f){state=state.copy(saturation=0f)}}
                item{FilterChip("Vivid",state.saturation==1.35f){state=state.copy(saturation=1.35f,contrast=1.1f)}}
                item{FilterChip("Soft",state.brightness==.08f){state=state.copy(brightness=.08f,contrast=.92f)}}
                item{FilterChip("Square crop",cropSquare){cropSquare=true}}
                item{FilterChip("Blur lines",false){}}
            }
            Text("Drag across the image to mark precise blur zones",Modifier.padding(horizontal=18.dp,vertical=4.dp),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable private fun FilterChip(text:String,selected:Boolean,onClick:()->Unit)=FilterChip(selected,onClick,label={Text(text)},shape=RoundedCornerShape(14.dp))

@Composable private fun History(entries:List<PhotoEntry>,onBack:()->Unit,onToggleFavourite:(Uri)->Unit){
    Scaffold(topBar={TopAppBar(title={Text("Your photos")},navigationIcon={IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,null)}})}){p->
        if(entries.isEmpty()) Box(Modifier.padding(p).fillMaxSize(),contentAlignment=Alignment.Center){Text("No photos yet.")}
        else LazyColumn(Modifier.padding(p).padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){items(entries){e->Card(shape=RoundedCornerShape(20.dp)){Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){AsyncImage(e.uri,null,Modifier.size(90.dp).clip(RoundedCornerShape(14.dp)),contentScale=ContentScale.Crop);Column(Modifier.padding(12.dp).weight(1f)){Text(e.task,fontWeight=FontWeight.SemiBold);Text(e.date,color=MaterialTheme.colorScheme.onSurfaceVariant);Text("Score ${e.score}/100",color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold)};IconButton(onClick={onToggleFavourite(e.uri)}){Icon(if(e.favourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,"Favourite")}}}}}
    }
}

@Composable private fun Favourites(entries:List<PhotoEntry>,onBack:()->Unit,onToggleFavourite:(Uri)->Unit){
    Scaffold(topBar={TopAppBar(title={Text("Favourites")},navigationIcon={IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,null)}})}){p->
        if(entries.isEmpty()) Box(Modifier.padding(p).fillMaxSize(),contentAlignment=Alignment.Center){Text("Favourite photos will appear here.")}
        else LazyColumn(Modifier.padding(p).padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){items(entries){e->Card(shape=RoundedCornerShape(22.dp)){Column{AsyncImage(e.uri,null,Modifier.fillMaxWidth().aspectRatio(1.2f),contentScale=ContentScale.Crop);Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(e.task,fontWeight=FontWeight.SemiBold);Text("${e.date} · ${e.score}/100",color=MaterialTheme.colorScheme.onSurfaceVariant)};IconButton(onClick={onToggleFavourite(e.uri)}){Icon(Icons.Default.Favorite,"Remove favourite")}}}}}}
    }
}

@Composable private fun Settings(theme:SnapperTheme,onTheme:(SnapperTheme)->Unit,onBack:()->Unit){
    Scaffold(topBar={TopAppBar(title={Text("Themes")},navigationIcon={IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,null)}})}){p->
        LazyColumn(Modifier.padding(p).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){items(SnapperTheme.values().toList()){t->Card(Modifier.fillMaxWidth().clickable{onTheme(t)},shape=RoundedCornerShape(22.dp)){Row(Modifier.padding(18.dp),verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(themePreviewColor(t)));Spacer(Modifier.width(16.dp));Column(Modifier.weight(1f)){Text(themeName(t),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold);Text(themeDescription(t),color=MaterialTheme.colorScheme.onSurfaceVariant)};if(t==theme)Icon(Icons.Default.Check,null,tint=MaterialTheme.colorScheme.primary)}}}}
    }
}
private fun themeName(t:SnapperTheme)=when(t){SnapperTheme.GOOGLE->"Google";SnapperTheme.APPLE->"Apple";SnapperTheme.FRUTIGER_AERO->"Frutiger Aero";SnapperTheme.CYBERPUNK->"Cyberpunk";SnapperTheme.BRUTALIST->"Brutalist";SnapperTheme.PAINTING->"Painting";SnapperTheme.PAPER->"Paper";SnapperTheme.BLUEPRINT->"Blueprint"}
private fun themeDescription(t:SnapperTheme)=when(t){SnapperTheme.GOOGLE->"Clean, bright and Material-inspired";SnapperTheme.APPLE->"Soft, minimal and airy";SnapperTheme.FRUTIGER_AERO->"Glossy sky, water and fresh-tech feeling";SnapperTheme.CYBERPUNK->"Dark neon interface";SnapperTheme.BRUTALIST->"Bold blocks and high contrast";SnapperTheme.PAINTING->"Warm artistic palette";SnapperTheme.PAPER->"Tactile paper notebook aesthetic";SnapperTheme.BLUEPRINT->"Technical blue drafting style"}
private fun themePreviewColor(t:SnapperTheme)=when(t){SnapperTheme.GOOGLE->Color(0xFF1A73E8);SnapperTheme.APPLE->Color(0xFF007AFF);SnapperTheme.FRUTIGER_AERO->Color(0xFF4CC9F0);SnapperTheme.CYBERPUNK->Color(0xFFFF2BD6);SnapperTheme.BRUTALIST->Color.Black;SnapperTheme.PAINTING->Color(0xFF8E4B3A);SnapperTheme.PAPER->Color(0xFFF7F1E3);SnapperTheme.BLUEPRINT->Color(0xFF073B63)}

@Composable private fun MapSection(entries:List<PhotoEntry>,onBack:()->Unit){
    val context=LocalContext.current
    var mapReady by remember{mutableStateOf(false)}
    var download by remember{mutableStateOf(0f)}
    var downloading by remember{mutableStateOf(false)}
    val points=entries.mapNotNull{e->if(e.latitude!=null&&e.longitude!=null) LatLng(e.latitude,e.longitude) else null}
    LaunchedEffect(Unit){MapLibre.getInstance(context)}
    Scaffold(topBar={TopAppBar(title={Text("Map")},navigationIcon={IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,null)}},actions={TextButton(onClick={downloadWorldMap(context){v->download=v}}){Text("Download")}})}){p->
        Column(Modifier.padding(p).fillMaxSize()){
            Box(Modifier.fillMaxWidth().weight(1f)){AndroidView(factory={ctx->MapView(ctx).also{it.onCreate(null);it.getMapAsync{map->map.setStyle(Style.Builder().fromUri(MAP_STYLE_URL));mapReady=true;addHeatmap(map,points)}}},modifier=Modifier.fillMaxSize(),update={})
                if(!mapReady)CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
            if(downloading||download>0f)LinearProgressIndicator(progress={download.coerceIn(0f,1f)},Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("Photo heat map",fontWeight=FontWeight.Bold);Text("${points.size} geotagged photos",color=MaterialTheme.colorScheme.onSurfaceVariant)};Text(if(downloading) "Downloading world map…" else "Offline map target: ~2 GB",style=MaterialTheme.typography.labelMedium)}
        }
    }
}

private fun addHeatmap(map:org.maplibre.android.maps.MapLibreMap,points:List<LatLng>){
    if(points.isEmpty())return
    val features=JSONArray()
    points.forEach{p->features.put(JSONObject().apply{put("type","Feature");put("geometry",JSONObject().apply{put("type","Point");put("coordinates",JSONArray().put(p.longitude).put(p.latitude))})})}
    val collection=JSONObject().apply{put("type","FeatureCollection");put("features",features)}
    val source=GeoJsonSource("snapper-heat",collection.toString());map.style?.addSource(source)
    map.style?.addLayer(HeatmapLayer("snapper-heat-layer","snapper-heat").withProperties(
        heatmapRadius(28f),
        heatmapOpacity(0.8f),
        heatmapIntensity(1.2f)
    ))
}
private fun downloadWorldMap(context:Context,onProgress:(Float)->Unit){
    // The app downloads the world map as an offline MapLibre region instead of putting
    // gigabytes of tiles inside the APK. The actual size depends on the licensed tile
    // provider and zoom range; the UI treats ~2 GB as the target budget.
    val manager = OfflineManager.getInstance(context)
    manager.setOfflineMapboxTileCountLimit(2_000_000L)
    val bounds = LatLngBounds.Builder().include(LatLng(-85.0,-180.0)).include(LatLng(85.0,180.0)).build()
    val definition = OfflineTilePyramidRegionDefinition(MAP_STYLE_URL, bounds, 0.0, 8.0, 1f)
    manager.createOfflineRegion(definition, "snapper-world".toByteArray(), object: OfflineManager.CreateOfflineRegionCallback {
        override fun onCreate(offlineRegion: OfflineRegion) {
            offlineRegion.setObserver(object: OfflineRegion.OfflineRegionObserver {
                override fun onStatusChanged(status: OfflineRegionStatus) {
                    val required = status.requiredResourceCount.coerceAtLeast(1L)
                    onProgress((status.completedResourceCount.toDouble()/required.toDouble()).toFloat().coerceIn(0f,1f))
                    if(status.isComplete) offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                }
                override fun onError(error: org.maplibre.android.offline.OfflineRegionError) { onProgress(0f) }
                override fun mapboxTileCountLimitExceeded(limit: Long) { onProgress(0f) }
            })
            offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
        }
        override fun onError(error: String) { onProgress(0f) }
    })
}
private const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"


private fun loadEntries(context:Context):List<PhotoEntry>{val p=context.getSharedPreferences("snapper",0);return p.getStringSet("entries",emptySet())!!.mapNotNull{val x=it.split("|");if(x.size<4)null else PhotoEntry(Uri.parse(x[0]),x[1],x[2].toIntOrNull()?:0,x[3],x.getOrNull(4)?.toDoubleOrNull(),x.getOrNull(5)?.toDoubleOrNull(),x.getOrNull(6)?.toBoolean()?:false)}}
private fun saveEntries(context:Context,entries:List<PhotoEntry>){context.getSharedPreferences("snapper",0).edit().putStringSet("entries",entries.take(100).map{"${it.uri}|${it.task}|${it.score}|${it.date}|${it.latitude?:""}|${it.longitude?:""}|${it.favourite}"}.toSet()).apply()}
private fun saveTheme(context:Context,t:SnapperTheme){context.getSharedPreferences("snapper",0).edit().putString("theme",t.name).apply()}
private fun loadTheme(context:Context)=runCatching{SnapperTheme.valueOf(context.getSharedPreferences("snapper",0).getString("theme",SnapperTheme.GOOGLE.name)!!)}.getOrDefault(SnapperTheme.GOOGLE)
private fun photoLocation(context:Context,uri:Uri):Pair<Double,Double>?=runCatching{context.contentResolver.openInputStream(uri)?.use{input->val exif=ExifInterface(input);val latLong=exif.latLong;latLong?.let{it[0] to it[1]}}}.getOrNull()
private fun currentLocation(context:Context):Pair<Double,Double>?=runCatching{
    if(context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED && context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED) return@runCatching null
    val locationClient=LocationServices.getFusedLocationProviderClient(context)
    var result: Pair<Double,Double>? = null
    val latch=java.util.concurrent.CountDownLatch(1)
    locationClient.lastLocation.addOnSuccessListener { l -> if(l!=null) result=l.latitude to l.longitude; latch.countDown() }.addOnFailureListener { latch.countDown() }
    latch.await(1200, java.util.concurrent.TimeUnit.MILLISECONDS)
    result
}.getOrNull()


private fun saveWidgetState(context: Context, task: DailyTask, uri: Uri, score: Int) {
    context.getSharedPreferences("snapper_widget", Context.MODE_PRIVATE).edit()
        .putString("date", todayKey()).putString("task", task.title).putString("subtitle", task.subtitle)
        .putString("uri", uri.toString()).putInt("score", score).putBoolean("completed", true).apply()
}

// ---------------------------------------------------------------------------
// Snapper core logic: daily challenge generation, gallery query, capture,
// scoring (color HSV analysis + TFLite object model with ML Kit fallback) and
// non-destructive edit export. These functions are the glue between the UI and
// the on-device analysis described in README.md.
// ---------------------------------------------------------------------------

/** The 40 object classes Snapper can challenge the user with, matching assets/snapper_labels.txt. */
private val SNAPPER_OBJECT_LABELS = listOf(
    "cup", "bicycle", "tree", "flower", "car", "chair", "book", "shoe", "sunglasses", "umbrella",
    "house", "dog", "cat", "apple", "backpack", "watch", "lamp", "potted plant", "window", "door",
    "headphones", "mobile phone", "laptop", "keyboard", "pen", "pencil", "guitar", "ball", "traffic light", "sofa",
    "bed", "plate", "fork", "hat", "glasses", "suitcase", "toy", "boot", "scooter", "bus"
)

/** Stable calendar-day key used for "today" comparisons and history stamps. */
internal fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

/** Whole days since the Unix epoch; used to make the daily challenge deterministic per day. */
private fun dayIndex(): Long = System.currentTimeMillis() / 86_400_000L

/**
 * Deterministic daily challenge. Even day-indices yield an object challenge drawn from the 40
 * Snapper classes; odd day-indices generate a color challenge from an arbitrary HSV target so the
 * pool of color tasks is effectively unlimited (see README "Unlimited color challenges").
 */
internal fun taskForToday(): DailyTask {
    val day = dayIndex()
    return if (day % 2L == 0L) {
        val label = SNAPPER_OBJECT_LABELS[((day / 2L) % SNAPPER_OBJECT_LABELS.size).toInt()]
        val article = if (label.firstOrNull()?.lowercaseChar() in listOf('a', 'e', 'i', 'o', 'u')) "an" else "a"
        DailyTask(
            title = "Find $article $label",
            subtitle = "Photograph $article $label and frame it as the clear subject.",
            label = label
        )
    } else {
        val rng = Random(day)
        val hue = rng.nextInt(360).toFloat()
        val sat = 0.35f + rng.nextFloat() * 0.6f
        val value = 0.45f + rng.nextFloat() * 0.5f
        val argb = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))
        val name = colorNameFor(hue, sat, value)
        DailyTask(
            title = "Capture $name",
            subtitle = "Fill the frame with something $name.",
            color = Color(argb),
            colorName = name,
            targetArgb = argb
        )
    }
}

/** Human-readable name for an HSV color, e.g. "muted teal" or "vivid violet". */
private fun colorNameFor(hue: Float, sat: Float, value: Float): String {
    val tone = when {
        sat < 0.30f -> "muted"
        value < 0.50f -> "deep"
        sat > 0.80f && value > 0.80f -> "vivid"
        value > 0.85f -> "bright"
        sat < 0.55f -> "soft"
        else -> "rich"
    }
    val h = ((hue % 360f) + 360f) % 360f
    val hueName = when {
        h < 15f || h >= 345f -> "red"
        h < 45f -> "orange"
        h < 70f -> "yellow"
        h < 95f -> "lime"
        h < 150f -> "green"
        h < 175f -> "teal"
        h < 200f -> "cyan"
        h < 245f -> "blue"
        h < 275f -> "indigo"
        h < 310f -> "violet"
        h < 335f -> "magenta"
        else -> "pink"
    }
    return "$tone $hueName"
}

/** Content URIs of images added to the device gallery since midnight today (newest first). */
private fun queryTodayPhotos(context: Context): List<Uri> {
    val uris = mutableListOf<Uri>()
    val midnight = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis / 1000L
    val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val projection = arrayOf(MediaStore.Images.Media._ID)
    val selection = "${MediaStore.Images.Media.DATE_ADDED} >= ?"
    val args = arrayOf(midnight.toString())
    val sort = "${MediaStore.Images.Media.DATE_ADDED} DESC"
    runCatching {
        context.contentResolver.query(collection, projection, selection, args, sort)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            while (c.moveToNext() && uris.size < 60) {
                uris.add(ContentUris.withAppendedId(collection, c.getLong(idCol)))
            }
        }
    }
    return uris
}

/** Persist a freshly captured bitmap into the shared gallery under Pictures/Snapper. */
private fun saveBitmap(context: Context, bitmap: Bitmap): Uri {
    val resolver = context.contentResolver
    val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "snapper_${System.currentTimeMillis()}.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Snapper")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(collection, values) ?: return Uri.EMPTY
    resolver.openOutputStream(uri)?.use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out) }
    values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
    resolver.update(uri, values, null, null)
    return uri
}

/** Decode a (possibly large) image URI, downsampling so the longest edge is at most [maxDim]. */
private fun loadBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    val largest = max(bounds.outWidth, bounds.outHeight)
    while (largest > 0 && largest / sample > maxDim) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}.getOrNull()

/** Build a saturation/contrast/brightness color matrix from the editor state. */
private fun buildColorMatrix(state: EditState): ColorMatrix {
    val matrix = ColorMatrix().apply { setSaturation(state.saturation) }
    val c = state.contrast
    val t = (1f - c) * 0.5f * 255f
    matrix.postConcat(ColorMatrix(floatArrayOf(
        c, 0f, 0f, 0f, t,
        0f, c, 0f, 0f, t,
        0f, 0f, c, 0f, t,
        0f, 0f, 0f, 1f, 0f
    )))
    val b = state.brightness * 255f
    matrix.postConcat(ColorMatrix(floatArrayOf(
        1f, 0f, 0f, 0f, b,
        0f, 1f, 0f, 0f, b,
        0f, 0f, 1f, 0f, b,
        0f, 0f, 0f, 1f, 0f
    )))
    return matrix
}

/** Apply the editor adjustments (and optional square crop) and export the final image. */
private suspend fun saveEditedPhoto(context: Context, uri: Uri, state: EditState, cropSquare: Boolean): Uri =
    withContext(Dispatchers.IO) {
        var bmp = loadBitmap(context, uri, 2048) ?: return@withContext uri
        if (cropSquare) {
            val side = min(bmp.width, bmp.height)
            bmp = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
        }
        val out = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(buildColorMatrix(state)) }
        android.graphics.Canvas(out).drawBitmap(bmp, 0f, 0f, paint)
        saveBitmap(context, out)
    }

/** Score the original/cropped photo against the day's task before any edits are applied. */
private suspend fun judgePhoto(context: Context, uri: Uri, task: DailyTask): Int =
    withContext(Dispatchers.Default) {
        val bitmap = loadBitmap(context, uri, 1024) ?: return@withContext 0
        if (task.targetArgb != null) scoreColor(bitmap, task.targetArgb)
        else scoreObject(context, bitmap, task.label)
    }

/** Continuous HSV closeness of the photo to a target color, averaged over a sampled grid. */
private fun scoreColor(bitmap: Bitmap, targetArgb: Int): Int {
    val target = FloatArray(3)
    android.graphics.Color.colorToHSV(targetArgb, target)
    val step = max(1, max(bitmap.width, bitmap.height) / 96)
    val hsv = FloatArray(3)
    var sum = 0.0
    var count = 0
    var y = 0
    while (y < bitmap.height) {
        var x = 0
        while (x < bitmap.width) {
            android.graphics.Color.colorToHSV(bitmap.getPixel(x, y), hsv)
            var dh = abs(hsv[0] - target[0]); if (dh > 180f) dh = 360f - dh
            val hueClose = 1f - dh / 180f
            val satClose = 1f - abs(hsv[1] - target[1])
            val valClose = 1f - abs(hsv[2] - target[2])
            sum += (hueClose * 0.6f + satClose * 0.2f + valClose * 0.2f).coerceIn(0f, 1f).toDouble()
            count++
            x += step
        }
        y += step
    }
    if (count == 0) return 0
    return ((sum / count) * 100).toInt().coerceIn(0, 100)
}

/**
 * Object-recognition score for an object challenge, 0..100. Runs the bundled MobileNet v1 ImageNet
 * classifier (assets/snapper_objects.tflite) and Google ML Kit's on-device labeler, then takes the
 * higher confidence. The ImageNet model gives fine-grained coverage (guitar, laptop, keyboard,
 * umbrella, bus, scooter, ...); ML Kit covers broad everyday categories (tree, flower, dog, cat,
 * door, window, ...).
 */
private suspend fun scoreObject(context: Context, bitmap: Bitmap, label: String?): Int {
    if (label == null) return 0
    val tflite = runCatching { scoreWithTflite(context, bitmap, label) }.getOrNull() ?: 0
    val mlkit = runCatching { scoreWithMlKit(bitmap, label) }.getOrNull() ?: 0
    return max(tflite, mlkit)
}

/**
 * ImageNet (1001-class) label keywords that count as each Snapper object class. An empty list means
 * the bundled model offers nothing useful for that class, so scoring relies on ML Kit. Single-word
 * terms match a whole word in the ImageNet label; multi-word terms match as a substring.
 */
private val IMAGENET_TERMS: Map<String, List<String>> = mapOf(
    "cup" to listOf("cup", "mug"),
    "bicycle" to listOf("bicycle", "bike"),
    "tree" to listOf(),
    "flower" to listOf("daisy"),
    "car" to listOf("convertible", "jeep", "limousine", "cab", "sports car", "beach wagon"),
    "chair" to listOf("chair", "throne"),
    "book" to listOf("bookcase", "bookshop", "book jacket"),
    "shoe" to listOf("clog", "loafer", "sandal", "running shoe"),
    "sunglasses" to listOf("sunglass", "sunglasses"),
    "umbrella" to listOf("umbrella"),
    "house" to listOf(),
    "dog" to listOf(),
    "cat" to listOf(),
    "apple" to listOf("granny smith"),
    "backpack" to listOf("backpack", "knapsack"),
    "watch" to listOf("watch", "stopwatch"),
    "lamp" to listOf("lamp", "lampshade"),
    "potted plant" to listOf("pot"),
    "window" to listOf("window screen", "window shade"),
    "door" to listOf("sliding door"),
    "headphones" to listOf(),
    "mobile phone" to listOf("cellular", "telephone"),
    "laptop" to listOf("laptop", "notebook"),
    "keyboard" to listOf("keyboard"),
    "pen" to listOf("ballpoint", "fountain pen"),
    "pencil" to listOf("pencil"),
    "guitar" to listOf("guitar", "banjo"),
    "ball" to listOf("ball", "basketball", "baseball"),
    "traffic light" to listOf("traffic light"),
    "sofa" to listOf("couch"),
    "bed" to listOf("crib", "cradle", "four-poster"),
    "plate" to listOf("plate"),
    "fork" to listOf(),
    "hat" to listOf("sombrero", "bonnet", "cowboy hat"),
    "glasses" to listOf("sunglass", "sunglasses"),
    "suitcase" to listOf(),
    "toy" to listOf("teddy"),
    "boot" to listOf("boot"),
    "scooter" to listOf("moped", "motor scooter"),
    "bus" to listOf("school bus", "minibus", "trolleybus")
)

private fun imagenetMatches(target: String, imagenetLabel: String): Boolean {
    val terms = IMAGENET_TERMS[target] ?: return false
    if (terms.isEmpty()) return false
    val label = imagenetLabel.lowercase()
    val words = label.split(Regex("[^a-z]+")).filterTo(HashSet()) { it.isNotEmpty() }
    for (t in terms) {
        if (t.any { it == ' ' || it == '-' }) { if (label.contains(t)) return true }
        else if (t in words) return true
    }
    return false
}

private var imagenetLabelCache: List<String>? = null
private fun loadImagenetLabels(context: Context): List<String> =
    imagenetLabelCache ?: runCatching {
        context.assets.open("imagenet_labels.txt").bufferedReader().use { it.readLines() }
            .map { it.trim() }.filter { it.isNotEmpty() }
    }.getOrDefault(emptyList()).also { imagenetLabelCache = it }

/**
 * Run the bundled MobileNet v1 (1001-class ImageNet, uint8 quantized) classifier and sum the
 * probability mass of every ImageNet class mapped to [label]. Input is raw 0..255 RGB bytes (the
 * model's input quantization normalizes them); output is uint8, dequantized by 1/256. Returns null
 * when the model/labels are unavailable or nothing maps to [label], so the caller falls back to ML Kit.
 */
private fun scoreWithTflite(context: Context, bitmap: Bitmap, label: String): Int? {
    val terms = IMAGENET_TERMS[label]
    if (terms == null || terms.isEmpty()) return null
    val labels = loadImagenetLabels(context)
    if (labels.isEmpty()) return null
    val modelBytes = runCatching { context.assets.open("snapper_objects.tflite").use { it.readBytes() } }.getOrNull()
        ?: return null
    val modelBuffer = ByteBuffer.allocateDirect(modelBytes.size).order(ByteOrder.nativeOrder())
    modelBuffer.put(modelBytes); modelBuffer.rewind()
    Interpreter(modelBuffer).use { interpreter ->
        val scaled = Bitmap.createScaledBitmap(bitmap, 224, 224, true)
        val input = ByteBuffer.allocateDirect(224 * 224 * 3).order(ByteOrder.nativeOrder())
        val pixels = IntArray(224 * 224)
        scaled.getPixels(pixels, 0, 224, 0, 0, 224, 224)
        for (p in pixels) {
            input.put(((p shr 16) and 0xFF).toByte())
            input.put(((p shr 8) and 0xFF).toByte())
            input.put((p and 0xFF).toByte())
        }
        input.rewind()
        val n = labels.size
        val output = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder())
        interpreter.run(input, output)
        var prob = 0f
        for (i in 0 until n) {
            val q = output.get(i).toInt() and 0xFF
            if (q != 0 && imagenetMatches(label, labels[i])) prob += q * 0.00390625f
        }
        return (prob.coerceIn(0f, 1f) * 100f).toInt().coerceIn(0, 100)
    }
}

/** ML Kit on-device image labeling fallback: confidence that the target label is present. */
private suspend fun scoreWithMlKit(bitmap: Bitmap, label: String): Int =
    suspendCancellableCoroutine { cont ->
        val labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
        val target = label.lowercase()
        labeler.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { results ->
                var best = 0f
                for (r in results) {
                    val text = r.text.lowercase()
                    if ((text == target || text.contains(target) || target.contains(text)) && r.confidence > best) {
                        best = r.confidence
                    }
                }
                cont.resume((best * 100f).toInt().coerceIn(0, 100))
            }
            .addOnFailureListener { cont.resume(0) }
    }

// The Glance home-screen widget lives in SnapperWidget.kt so that its Glance layout/text
// imports do not collide with the Compose Foundation/Material imports used above.
