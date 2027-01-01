package ru.v380home

import android.content.ContentValues
import android.os.Bundle
import android.provider.MediaStore
import android.view.TextureView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { V380HomeScreen() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun V380HomeScreen() {
    val context = LocalContext.current
    var address by remember { mutableStateOf("192.168.1.4") }
    var username by remember { mutableStateOf("admin") }
    var password by remember { mutableStateOf("") }
    var path by remember { mutableStateOf("/live/ch00_0") }
    var status by remember { mutableStateOf("Ожидание подключения") }
    var muted by remember { mutableStateOf(false) }
    var textureView by remember { mutableStateOf<TextureView?>(null) }
    var player by remember { mutableStateOf<ExoPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose { player?.release(); player = null }
    }

    fun connect() {
        try {
            player?.release()
            val p = ExoPlayer.Builder(context).build()
            p.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    status = when (playbackState) {
                        Player.STATE_BUFFERING -> "Подключение / буферизация…"
                        Player.STATE_READY -> "Видео получено"
                        Player.STATE_ENDED -> "Поток завершён"
                        else -> status
                    }
                }
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    status = "Ошибка потока: ${error.errorCodeName}"
                }
            })
            p.volume = if (muted) 0f else 1f
            textureView?.let { p.setVideoTextureView(it) }
            val authority = if (username.isBlank()) "" else
                username + (if (password.isNotEmpty()) ":$password" else "") + "@"
            val url = "rtsp://$authority$address$path"
            val item = MediaItem.fromUri(url)
            val source = RtspMediaSource.Factory()
                .setForceUseRtpTcp(true)
                .createMediaSource(item)
            p.setMediaSource(source)
            p.prepare()
            p.playWhenReady = true
            player = p
            status = "Запрос подключения отправлен"
        } catch (e: Exception) {
            status = "Не удалось запустить поток: ${e.message ?: "ошибка"}"
        }
    }

    fun saveFrame() {
        val bitmap = textureView?.bitmap
        if (bitmap == null) {
            Toast.makeText(context, "Кадр пока недоступен", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val name = "V380_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/V380Home")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use {
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it)
                }
                Toast.makeText(context, "Снимок сохранён: Pictures/V380Home", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Не удалось сохранить снимок", Toast.LENGTH_SHORT).show()
        }
    }

    MaterialTheme {
        Scaffold(topBar = { TopAppBar(title = { Text("V380 Home") }) }) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AndroidView(
                    factory = { ctx -> TextureView(ctx).also { textureView = it; player?.setVideoTextureView(it) } },
                    modifier = Modifier.fillMaxWidth().height(220.dp)
                )
                Text(status, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(address, { address = it }, label = { Text("IP камеры") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(username, { username = it }, label = { Text("Логин") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(password, { password = it }, label = { Text("Пароль (хранится только в памяти экрана)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(path, { path = it }, label = { Text("Путь RTSP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = { connect() }, modifier = Modifier.fillMaxWidth()) { Text("Подключиться") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = {
                        muted = !muted
                        player?.volume = if (muted) 0f else 1f
                    }, modifier = Modifier.weight(1f)) { Text(if (muted) "Включить звук" else "Выключить звук") }
                    OutlinedButton(onClick = { saveFrame() }, modifier = Modifier.weight(1f)) { Text("Снимок") }
                }
                Text(
                    "Тестовая версия 0.1.0. Сейчас проверяем RTSP-видео и снимки. " +
                    "Непрерывная запись, запись по движению и удалённый доступ будут добавляться после проверки базового подключения.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
