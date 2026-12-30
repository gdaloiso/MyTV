package com.mytv.ui

import android.app.Activity
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.withFrameNanos
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.Util
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.height
import com.mytv.data.Channel
import com.mytv.data.Epg
import kotlinx.coroutines.delay

private data class Retry(val url: String, val n: Int, val delayMs: Long)

@Composable
fun PlayerScreen(
    channels: List<Channel>,
    epg: Epg,
    notice: String?,
    onNoticeShown: () -> Unit,
    index: Int,
    onIndexChange: (Int) -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    // Su telefono (niente leanback) servono controlli touch; su TV restano i suggerimenti del telecomando.
    val touchUi = remember {
        !context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }
    val channel = channels[index]
    // Orologio per la guida programmi: si aggiorna ogni 30 secondi.
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { delay(30_000); nowMs = System.currentTimeMillis() }
    }
    var buffering by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var overlayTick by remember { mutableStateOf(0) }
    var overlayVisible by remember { mutableStateOf(true) }
    var showList by remember { mutableStateOf(false) }
    // Canale "sfogliato" con Su/Giù: cambia solo l'overlay, si sintonizza con OK. null = nessuna anteprima.
    var browseIndex by remember { mutableStateOf<Int?>(null) }
    val focus = remember { FocusRequester() }

    val player = remember {
        ExoPlayer.Builder(context).build().apply { playWhenReady = true }
    }

    // --- Affidabilità dello stream: riconnessione automatica con attesa crescente ---
    var attempt by remember { mutableStateOf(0) }       // tentativi di riconnessione consecutivi
    var loadEpoch by remember { mutableStateOf(0) }     // cambia a ogni (ri)caricamento della sorgente
    var retryRequest by remember { mutableStateOf<Retry?>(null) }
    val channelUrl by rememberUpdatedState(channel.url)
    val bufferingNow by rememberUpdatedState(buffering)
    val errorNow by rememberUpdatedState(error)

    /** Programma un nuovo tentativo: attesa 1, 2, 4, 8, poi 15 secondi (0 se [immediate]). */
    fun requestRetry(immediate: Boolean = false) {
        attempt += 1
        val wait = if (immediate) 0L else minOf(1000L shl (attempt - 1).coerceAtMost(4), 15_000L)
        retryRequest = Retry(channelUrl, attempt, wait)
    }

    /** (Ri)crea la sorgente del canale: rifà anche la richiesta del link, quindi rinnova i token (es. Rai). */
    fun prepareSource() {
        loadEpoch++
        val factory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(10_000)
            .apply { channel.userAgent?.let { setUserAgent(it) } }
        try {
            // URL senza estensione riconoscibile (es. relinker Rai .htm -> redirect a m3u8):
            // negli stream IPTV il caso più comune è HLS, quindi lo forzo.
            val item = MediaItem.Builder().setUri(channel.url).apply {
                if (Util.inferContentType(Uri.parse(channel.url)) == C.CONTENT_TYPE_OTHER) {
                    setMimeType(MimeTypes.APPLICATION_M3U8)
                }
            }.build()
            // Pochi tentativi interni per errori passeggeri sui segmenti (di più restano in
            // "caricamento" senza avvisare): poi la riconnessione la gestisce l'app, con messaggio.
            val source = DefaultMediaSourceFactory(factory)
                .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(3))
                .createMediaSource(item)
            player.setMediaSource(source)
            player.prepare()
            player.playWhenReady = true
        } catch (e: Exception) {
            buffering = false
            error = "Formato non supportato (${e.message})"
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) { error = null; attempt = 0 }
            }

            override fun onPlayerError(e: PlaybackException) {
                error = "Impossibile riprodurre il canale (${e.errorCodeName})"
                requestRetry()
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }

    // Esegue il tentativo programmato (ignorato se nel frattempo si è cambiato canale).
    LaunchedEffect(retryRequest) {
        val r = retryRequest ?: return@LaunchedEffect
        if (r.url != channel.url) return@LaunchedEffect
        delay(r.delayMs)
        buffering = true
        prepareSource()
    }

    // Stream bloccato: se resta in caricamento per 20 secondi si riprova da capo.
    LaunchedEffect(buffering, loadEpoch, channel.url) {
        if (buffering) {
            delay(20_000)
            if (buffering) requestRetry()
        }
    }

    // Rete tornata dopo una caduta: se il canale era in errore o fermo, riprova subito.
    DisposableEffect(context) {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        var first = true // il sistema segnala subito la rete già presente: lo ignoro
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (first) { first = false; return }
                if (errorNow != null || bufferingNow) requestRetry(immediate = true)
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(cb, Handler(Looper.getMainLooper())) }
        onDispose { runCatching { cm.unregisterNetworkCallback(cb) } }
    }

    // Come una TV: se l'app esce di scena (tasto Home, altra app) il canale si ferma;
    // al ritorno riparte in diretta.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, player) {
        var stopped = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> { player.stop(); stopped = true }
                Lifecycle.Event.ON_START -> if (stopped) {
                    stopped = false
                    player.seekToDefaultPosition()
                    player.prepare()
                    player.playWhenReady = true
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Come una TV: finché il player è in primo piano lo schermo resta acceso,
    // così la Fire TV non avvia lo screensaver (anche con lista aperta o stream in errore).
    DisposableEffect(context) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    LaunchedEffect(channel.url) {
        error = null
        buffering = true
        attempt = 0
        retryRequest = null
        prepareSource()
        nowMs = System.currentTimeMillis()
        browseIndex = null
        overlayVisible = true
        overlayTick++
    }
    LaunchedEffect(overlayTick) {
        delay(6000)
        overlayVisible = false
        browseIndex = null
    }
    // Avviso (es. playlist aggiornata): resta visibile 8 secondi poi sparisce.
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(8000)
            onNoticeShown()
        }
    }
    // Quando la lista si chiude il focus torna alla superficie del player.
    LaunchedEffect(showList) { if (!showList) runCatching { focus.requestFocus() } }

    BackHandler(enabled = showList) { showList = false }
    // Gesto/tasto Indietro del telefono con overlay visibile: nasconde l'overlay e annulla lo sfoglio.
    BackHandler(enabled = !showList && (browseIndex != null || overlayVisible)) {
        browseIndex = null
        overlayVisible = false
    }

    // Su/Giù: sposta solo l'anteprima nell'overlay, senza cambiare il canale in onda.
    fun browse(delta: Int) {
        val n = channels.size
        browseIndex = (((browseIndex ?: index) + delta) % n + n) % n
        nowMs = System.currentTimeMillis()
        overlayVisible = true
        overlayTick++
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                // Indietro con la lista aperta: la chiude subito (al primo tocco), senza che il
                // sistema prima sposti/tolga il focus dalla riga.
                if (showList && ev.key.nativeKeyCode == AndroidKeyEvent.KEYCODE_BACK) {
                    if (ev.type == KeyEventType.KeyDown) showList = false
                    return@onPreviewKeyEvent true
                }
                // Indietro con l'overlay visibile (o durante lo sfoglio): lo nasconde e annulla
                // l'anteprima; solo a overlay chiuso un altro Indietro esce dall'app.
                if ((browseIndex != null || overlayVisible) && ev.key.nativeKeyCode == AndroidKeyEvent.KEYCODE_BACK) {
                    if (ev.type == KeyEventType.KeyDown) {
                        browseIndex = null
                        overlayVisible = false
                    }
                    return@onPreviewKeyEvent true
                }
                // Con la lista aperta i tasti li gestisce la lista stessa.
                if (showList || ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key.nativeKeyCode) {
                    AndroidKeyEvent.KEYCODE_DPAD_UP, AndroidKeyEvent.KEYCODE_CHANNEL_UP -> { browse(+1); true }
                    AndroidKeyEvent.KEYCODE_DPAD_DOWN, AndroidKeyEvent.KEYCODE_CHANNEL_DOWN -> { browse(-1); true }
                    AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER -> {
                        val target = browseIndex
                        if (target != null && target != index) {
                            onIndexChange(target) // sintonizza il canale sfogliato
                        } else {
                            browseIndex = null
                            showList = true
                        }
                        true
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_LEFT, AndroidKeyEvent.KEYCODE_MENU -> {
                        browseIndex = null
                        showList = true
                        true
                    }
                    else -> false
                }
            },
    ) {
        AndroidView(
            factory = { ctx -> PlayerView(ctx).apply { useController = false; this.player = player } },
            modifier = Modifier.fillMaxSize(),
        )
        // Su telefono: tocco sullo schermo per mostrare/nascondere l'overlay o chiudere la lista.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            when {
                                showList -> showList = false
                                overlayVisible -> {
                                    browseIndex = null
                                    overlayVisible = false
                                }
                                else -> {
                                    overlayVisible = true
                                    overlayTick++
                                }
                            }
                        },
                    )
                },
        )
        if (buffering && error == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center), color = Accent)
        }
        error?.let {
            Column(
                Modifier.align(Alignment.Center).clip(RoundedCornerShape(12.dp))
                    .background(Color(0xB0000000)).padding(horizontal = 32.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (attempt > 0) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = Accent, strokeWidth = 3.dp)
                    Text(
                        "Segnale perso, riconnessione in corso…", color = Color.White, fontSize = 20.sp,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    Text(
                        if (attempt >= 5) "Tentativo $attempt · il canale potrebbe essere offline, prova un altro canale"
                        else "Tentativo $attempt",
                        color = Color.LightGray, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp),
                    )
                } else {
                    Text(it, color = Color.White, fontSize = 20.sp)
                }
                Text("▲ ▼ sfoglia canali · OK lista canali", color = Color.Gray, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
        if (overlayVisible && !showList) {
            val browsing = browseIndex != null && browseIndex != index
            val shownIndex = browseIndex ?: index
            val shown = channels[shownIndex]
            val (current, next) = epg.nowAndNext(shown, nowMs)
            Column(
                Modifier.align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color(0x80000000)),
            ) {
                Column(Modifier.padding(start = 32.dp, end = 32.dp, top = 16.dp)) {
                    Text(
                        if (browsing) "Stai guardando: ${channel.number?.let { "$it. " } ?: ""}${channel.name}" else "In onda",
                        color = Color.Gray, fontSize = 12.sp,
                    )
                    Text("${shown.number?.let { "$it. " } ?: ""}${shown.name}", color = Color.White, fontSize = 22.sp)
                    if (current != null) {
                        Text(
                            "${formatTime(current.start)} – ${formatTime(current.stop)}  ${current.title}",
                            color = Accent, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                        )
                    }
                }
                if (current != null) {
                    // Barra di avanzamento a tutta larghezza, fino al bordo destro dello schermo.
                    val total = (current.stop - current.start).coerceAtLeast(1)
                    val progress = ((nowMs - current.start).toFloat() / total).coerceIn(0f, 1f)
                    Box(Modifier.fillMaxWidth().height(4.dp).background(Color(0x55FFFFFF))) {
                        Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(Accent))
                    }
                }
                Column(Modifier.padding(start = 32.dp, end = 32.dp, top = 8.dp, bottom = 16.dp)) {
                    if (current != null) {
                        current.desc?.let {
                            Text(
                                it, color = Color.LightGray, fontSize = 13.sp, maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (next != null) {
                            Text(
                                "Poi ${formatTime(next.start)}  ${next.title}",
                                color = Color.Gray, fontSize = 13.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    } else {
                        Text(shown.group, color = Color.LightGray, fontSize = 14.sp)
                    }
                    // Cosa si può premere: pulsanti touch su telefono, suggerimenti telecomando su TV.
                    if (touchUi) {
                        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            TouchChip("Canali") {
                                browseIndex = null
                                showList = true
                            }
                            TouchChip("Impostazioni") { onSettings() }
                        }
                    } else {
                        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            KeyHint("▲ ▼", "Sfoglia")
                            if (browsing) {
                                KeyHint("OK", "Guarda questo canale", highlight = true)
                                KeyHint("Indietro", "Annulla")
                            } else {
                                KeyHint("OK", "Lista canali")
                            }
                        }
                    }
                }
            }
        }
        notice?.let {
            Text(
                it,
                color = Color.White, fontSize = 15.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xCC000000))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
        if (showList) {
            ChannelPanel(
                channels = channels,
                epg = epg,
                nowMs = nowMs,
                currentIndex = index,
                onSelect = { onIndexChange(it); showList = false },
                onSettings = { showList = false; onSettings() },
                modifier = Modifier.align(Alignment.CenterStart),
            )
        }
    }
}

/** Pulsante toccabile per telefono. */
@Composable
private fun TouchChip(label: String, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontSize = 15.sp,
        modifier = Modifier
            .padding(end = 12.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Surface1)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}

/** Suggerimento di un tasto del telecomando: [key] in un riquadro + [label]. */
@Composable
private fun KeyHint(key: String, label: String, highlight: Boolean = false) {
    Row(Modifier.padding(end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            key,
            color = if (highlight) Color.Black else Color.White,
            fontSize = 12.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (highlight) Accent else Color(0x66FFFFFF))
                .padding(horizontal = 10.dp, vertical = 3.dp),
        )
        Text(
            label, color = if (highlight) Accent else Color.LightGray, fontSize = 13.sp,
            maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp),
        )
    }
}

private fun formatTime(ms: Long): String =
    java.text.SimpleDateFormat("HH:mm", java.util.Locale.ITALY).format(java.util.Date(ms))

@Composable
private fun ChannelPanel(
    channels: List<Channel>,
    epg: Epg,
    nowMs: Long,
    currentIndex: Int,
    onSelect: (Int) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val currentFocus = remember { FocusRequester() }
    val panelWidth = minOf(420.dp, (LocalConfiguration.current.screenWidthDp * 0.92f).dp)

    // Apre la lista già posizionata sul canale in onda, con il focus su di esso.
    LaunchedEffect(Unit) {
        listState.scrollToItem((currentIndex - 3).coerceAtLeast(0))
        withFrameNanos { }
        runCatching { currentFocus.requestFocus() }
    }

    Column(
        modifier
            .fillMaxHeight()
            .width(panelWidth)
            .background(Color(0xE60B0B0F))
            .padding(vertical = 16.dp, horizontal = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Canali", color = Accent, fontSize = 24.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
            Text(
                "Impostazioni",
                color = Color.White,
                fontSize = 14.sp,
                modifier = Modifier
                    .focusBorder(RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onSettings)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            itemsIndexed(channels, key = { i, c -> "$i${c.url}" }) { i, ch ->
                val shape = RoundedCornerShape(10.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .then(if (i == currentIndex) Modifier.focusRequester(currentFocus) else Modifier)
                        .focusBorder(shape)
                        .clip(shape)
                        .background(if (i == currentIndex) Color(0x33FF8A3D) else Color.Transparent)
                        .clickable { onSelect(i) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(ch.number?.toString() ?: "–", color = Color.Gray, fontSize = 16.sp, modifier = Modifier.width(36.dp))
                    Box(Modifier.size(width = 56.dp, height = 36.dp), contentAlignment = Alignment.Center) {
                        if (ch.logo != null) {
                            AsyncImage(ch.logo, ch.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                        }
                    }
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(
                            ch.name, color = Color.White, fontSize = 18.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        epg.nowAndNext(ch, nowMs).first?.let {
                            Text(
                                it.title, color = Color.Gray, fontSize = 13.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
