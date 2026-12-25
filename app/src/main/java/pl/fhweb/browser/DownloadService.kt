package pl.fhweb.browser

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.WebResponse
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.URLDecoder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.coroutineContext

private const val CHANNEL = "downloads"
private const val PROGRESS_ID = 1

fun safeName(name: String) =
    name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().trimStart('.').takeLast(120).ifBlank { "plik" }

private fun WebResponse.header(name: String) =
    headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

fun WebResponse.fileName(): String {
    val disposition = header("Content-Disposition")
    val encoded = disposition?.let { Regex("filename\\*\\s*=\\s*UTF-8''([^;]+)", RegexOption.IGNORE_CASE).find(it) }
    val name = encoded?.let { runCatching { URLDecoder.decode(it.groupValues[1].replace("+", "%2B"), "UTF-8") }.getOrNull() }
        ?: disposition?.let { Regex("filename\\s*=\\s*\"?([^\";]+)", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1) }
        ?: URLUtil.guessFileName(uri, null, mimeType())
    return safeName(name)
}

fun WebResponse.mimeType() = header("Content-Type")?.substringBefore(';')?.trim()?.ifBlank { null }

fun WebResponse.size() = header("Content-Length")?.toLongOrNull() ?: -1L

/** Usługa pierwszoplanowa, żeby system nie zamroził pobierania po wyjściu z aplikacji. */
class DownloadService : Service() {
    private val scope = MainScope()
    private var active = 0
    private val notifications by lazy { getSystemService<NotificationManager>()!! }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, "Pobieranie", NotificationManager.IMPORTANCE_LOW)
        )
        ServiceCompat.startForeground(
            this, PROGRESS_ID, progress("Pobieranie…", -1),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        while (true) {
            val response = queue.poll() ?: break
            active++
            scope.launch {
                val name = response.fileName()
                val uri = runCatching { withContext(Dispatchers.IO) { save(response, name) } }.getOrNull()
                notifyDone(name, uri, response.mimeType())
                active--
                stopWhenIdle()
            }
        }
        stopWhenIdle()
        return START_NOT_STICKY
    }

    private fun stopWhenIdle() {
        if (active > 0 || queue.isNotEmpty()) return
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // Android 15: limit czasu usług dataSync.
    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun save(response: WebResponse, name: String): Uri {
        val body = response.body ?: error("Pusta odpowiedź")
        val mime = response.mimeType()
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', ""))
            ?: "application/octet-stream"
        if (Build.VERSION.SDK_INT < 29) {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
            val base = name.substringBeforeLast('.')
            val ext = name.substring(base.length)
            var file = File(dir, name)
            var n = 1
            while (file.exists()) file = File(dir, "$base (${n++})$ext")
            try {
                body.use { input -> file.outputStream().use { copy(input, it, response.size(), name) } }
            } catch (e: Throwable) {
                file.delete()
                throw e
            }
            MediaScannerConnection.scanFile(this, arrayOf(file.path), arrayOf(mime), null)
            return Uri.fromFile(file)
        }
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("MediaStore")
        try {
            body.use { input -> contentResolver.openOutputStream(uri)!!.use { copy(input, it, response.size(), name) } }
            contentResolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Throwable) {
            contentResolver.delete(uri, null, null)
            throw e
        }
        return uri
    }

    private suspend fun copy(input: InputStream, output: OutputStream, total: Long, name: String) {
        val buffer = ByteArray(64 * 1024)
        var done = 0L
        var shownAt = 0L
        while (true) {
            coroutineContext.ensureActive()
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
            done += read
            val now = System.currentTimeMillis()
            if (now - shownAt > 500) {
                shownAt = now
                notifications.notify(PROGRESS_ID, progress(name, if (total > 0) (done * 100 / total).toInt() else -1))
            }
        }
    }

    private fun builder(title: String) = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_download)
        .setContentTitle(title)

    private fun progress(name: String, percent: Int): Notification = builder(name)
        .setProgress(100, percent.coerceIn(0, 100), percent < 0)
        .setContentText(if (percent >= 0) "$percent%" else null)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .build()

    private fun notifyDone(name: String, uri: Uri?, mime: String?) {
        val id = nextId++
        val notification = builder(name).setAutoCancel(true)
            .setContentText(if (uri != null) "Pobrano do folderu Pobrane" else "Pobieranie nie powiodło się")
        if (uri != null) {
            val open = if (uri.scheme == "content") {
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime ?: contentResolver.getType(uri))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)
            }
            notification.setContentIntent(
                PendingIntent.getActivity(this, id, open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
            )
        }
        notifications.notify(id, notification.build())
        if (uri != null) browser.toast("Pobrano: $name", Mark.Download) else browser.toast("Nie udało się pobrać: $name")
    }

    companion object {
        private val queue = ConcurrentLinkedQueue<WebResponse>()
        private var nextId = 100

        fun start(context: Context, response: WebResponse) {
            queue.add(response)
            try {
                ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
            } catch (e: IllegalStateException) { // aplikacja zdążyła zejść w tło
                queue.remove(response)
                response.body?.close()
                context.browser.toast("Nie można rozpocząć pobierania w tle")
            }
        }
    }
}
