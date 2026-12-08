@file:OptIn(ExperimentalMaterial3Api::class)

package app.kreda.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.kreda.R
import app.kreda.Section
import app.kreda.data.ApPayload
import app.kreda.ui.ErrorStrip
import app.kreda.ui.KredaTopBar
import app.kreda.ui.LocalSemantic
import org.json.JSONArray

private const val LOGIN_URL = "https://eduvulcan.pl/logowanie"
private const val AP_URL = "https://eduvulcan.pl/api/ap"

private enum class Step { Welcome, Web, Paste }

@Composable
fun Onboarding(connecting: Section<Unit>, onPayload: (String) -> Unit, onDemo: () -> Unit) {
    var step by rememberSaveable { mutableStateOf(Step.Welcome) }
    BackHandler(step != Step.Welcome) { step = Step.Welcome }

    // A failed connect attempt from the web login goes back to the welcome screen, where the error shows.
    LaunchedEffect(connecting.error) {
        if (connecting.error != null && step == Step.Web) step = Step.Welcome
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AnimatedContent(step,transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "onboarding") { s ->
            when (s) {
                Step.Welcome -> Welcome(
                    error = connecting.error,
                    onLogin = { step = Step.Web },
                    onPaste = { step = Step.Paste },
                    onDemo = onDemo,
                )
                Step.Web -> EduVulcanLogin(onPayload = onPayload, onClose = { step = Step.Welcome })
                Step.Paste -> PasteLogin(error = connecting.error, onSubmit = onPayload, onClose = { step = Step.Welcome })
            }
        }
        if (connecting.loading) ConnectingOverlay()
    }
}

@Composable
private fun Welcome(error: String?, onLogin: () -> Unit, onPaste: () -> Unit, onDemo: () -> Unit) {
    val brand = Brush.linearGradient(listOf(Color(0xFF1B6B57), Color(0xFF0F3D32)))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
                .background(brand)
                .statusBarsPadding()
                .padding(horizontal = 28.dp, vertical = 36.dp),
        ) {
            Column {
                Image(
                    painterResource(R.drawable.ic_launcher_foreground), null,
                    modifier = Modifier.size(96.dp).clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = 0.08f)),
                )
                Spacer(Modifier.height(20.dp))
                Text("Kreda", style = MaterialTheme.typography.displaySmall, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Plan, oceny i wiadomości ze szkoły.\nSzybko, czytelnie i bez kłódek.",
                    style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.85f),
                )
            }
        }

        Column(Modifier.padding(horizontal = 24.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Feature(Icons.Rounded.Bolt, "Wszystko na jednym ekranie", "Teraz trwająca lekcja, nowe oceny i sprawdziany.")
            Feature(Icons.Rounded.CloudOff, "Działa offline", "Ostatnio pobrane dane otwierają się od razu, nawet gdy dziennik leży.")
            Feature(Icons.Rounded.LockOpen, "Bez płatnych blokad", "Wiadomości, frekwencja i zmiana ucznia są po prostu dostępne.")
            Feature(Icons.Rounded.Lock, "Twoje hasło zostaje u Ciebie", "Logujesz się na stronie eduvulcan.pl, a klucz urządzenia leży w sejfie Androida.")

            if (error != null) ErrorStrip(error, onRetry = null)

            Spacer(Modifier.height(4.dp))
            Button(onClick = onLogin, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                Text("Zaloguj przez eduVULCAN", style = MaterialTheme.typography.titleSmall)
            }
            OutlinedButton(onClick = onDemo, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                Icon(Icons.Rounded.PlayArrow, null)
                Spacer(Modifier.width(8.dp))
                Text("Zobacz wersję demo")
            }
            TextButton(onClick = onPaste, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Mam dane z eduvulcan.pl/api/ap")
            }
            Text(
                "Kreda to niezależna aplikacja, niepowiązana z VULCAN sp. z o.o.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        app.kreda.ui.IconBadge(icon, MaterialTheme.colorScheme.primary, size = 42.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun EduVulcanLogin(onPayload: (String) -> Unit, onClose: () -> Unit) {
    var progress by remember { mutableIntStateOf(0) }
    var web by remember { mutableStateOf<WebView?>(null) }
    BackHandler {
        val w = web
        if (w != null && w.canGoBack()) w.goBack() else onClose()
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        KredaTopBar("Logowanie", onBack = onClose, actions = {
            TextButton(onClick = { web?.loadUrl(AP_URL) }) { Text("Gotowe") }
        })
        Text(
            "Zaloguj się jak zwykle. Gdy zobaczysz swój dziennik, Kreda połączy się sama (albo stuknij „Gotowe”).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        else Spacer(Modifier.height(4.dp))
        AndroidView(
            modifier = Modifier.fillMaxSize().imePadding(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
                    }
                    webViewClient = ApWatcher(onPayload)
                    loadUrl(LOGIN_URL)
                    web = this
                }
            },
            onRelease = { it.destroy() },
        )
    }
}

/** Once the user is signed in on eduvulcan.pl, opens /api/ap and hands its JSON back. */
private class ApWatcher(private val onPayload: (String) -> Unit) : WebViewClient() {
    private var requested = false
    private var attempts = 0
    private var delivered = false

    override fun onPageFinished(view: WebView, url: String) {
        if (delivered) return
        val uri = Uri.parse(url)
        val onSite = uri.host == "eduvulcan.pl"
        val path = uri.path.orEmpty()
        when {
            onSite && path.startsWith("/api/ap") -> view.evaluateJavascript(EXTRACT_JS) { result ->
                val text = runCatching { JSONArray("[$result]").getString(0) }.getOrDefault("")
                attempts++
                if (ApPayload.tokens(text).isNotEmpty() || attempts >= 3) {
                    delivered = true
                    onPayload(text)
                } else {
                    requested = false
                    view.loadUrl(LOGIN_URL)
                }
            }
            onSite && !path.startsWith("/logowanie") && !requested -> {
                requested = true
                view.loadUrl(AP_URL)
            }
        }
    }

    companion object {
        const val EXTRACT_JS =
            "(function(){var e=document.getElementById('ap');if(e&&e.value)return e.value;return document.body?document.body.innerText:'';})()"
    }
}

@Composable
private fun PasteLogin(error: String?, onSubmit: (String) -> Unit, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        KredaTopBar("Połącz ręcznie", onBack = onClose)
        Column(Modifier.padding(horizontal = 20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "1. Zaloguj się do eduvulcan.pl w przeglądarce.\n2. W tej samej karcie otwórz eduvulcan.pl/api/ap.\n3. Skopiuj całą zawartość strony i wklej ją poniżej.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Te dane są ważne tylko kilka minut i służą wyłącznie do sparowania tego telefonu.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth().height(200.dp),
                placeholder = { Text("{\"Tokens\":[\"eyJ…\"], …}") },
                textStyle = MaterialTheme.typography.bodySmall,
            )
            if (error != null) ErrorStrip(error, onRetry = null)
            Button(
                onClick = { onSubmit(text) },
                enabled = text.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("Połącz") }
        }
    }
}

@Composable
private fun ConnectingOverlay() {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(horizontal = 32.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = LocalSemantic.current.excellent)
                Spacer(Modifier.height(16.dp))
                Text("Łączenie z dziennikiem…", style = MaterialTheme.typography.titleSmall)
                Text("Rejestruję to urządzenie", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
