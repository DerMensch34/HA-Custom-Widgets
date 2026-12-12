package com.danila.hacustomwidgets

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.danila.hacustomwidgets.data.security.HomeAssistantConnection
import com.danila.hacustomwidgets.ui.HaCustomWidgetsTheme
import com.danila.hacustomwidgets.realtime.RealtimeNotificationAccess
import com.danila.hacustomwidgets.dashboard.DashboardWidgetConfigActivity
import com.danila.hacustomwidgets.dashboard.DashboardSettingsDestination
import com.danila.hacustomwidgets.dashboard.DashboardSettingsLaunchPolicy
import android.appwidget.AppWidgetManager
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.danila.hacustomwidgets.data.security.OAuthPolicy
import com.danila.hacustomwidgets.data.security.RouteKind
import com.danila.hacustomwidgets.data.security.ServerRoute

class MainActivity : ComponentActivity() {
    private val appContainer get() = (application as HaWidgetApplication).container
    private val realtimeGranted = mutableStateOf(false)
    private val savedConnection = mutableStateOf<HomeAssistantConnection?>(null, androidx.compose.runtime.neverEqualPolicy())
    private val authStatus = mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = appContainer
        savedConnection.value = container.connectionStore.load()
        if (container.connectionStore.hasUnreadableCredentials()) authStatus.value = tr(
            "Stored credentials cannot be decrypted. Enter the access token again; widget settings are kept.",
            "РќРµ СѓРґР°Р»РѕСЃСЊ СЂР°СЃС€РёС„СЂРѕРІР°С‚СЊ СЃРѕС…СЂР°РЅС‘РЅРЅС‹Р№ С‚РѕРєРµРЅ. Р’РІРµРґРёС‚Рµ С‚РѕРєРµРЅ РґРѕСЃС‚СѓРїР° Р·Р°РЅРѕРІРѕ; РЅР°СЃС‚СЂРѕР№РєРё РІРёРґР¶РµС‚РѕРІ СЃРѕС…СЂР°РЅРµРЅС‹.")
        realtimeGranted.value = RealtimeNotificationAccess.isGranted(this)
        setContent {
            HaCustomWidgetsTheme {
                ConnectionScreen(
                    initialUrl = savedConnection.value?.baseUrl.orEmpty(),
                    hasStoredToken = savedConnection.value != null,
                    authPanel = { legacyContent ->
                        AuthPanel(savedConnection.value, authStatus.value, container.discovery,
                            legacyContent = legacyContent,
                            onLogin = { url ->
                                // LLAT-only sign-in: no browser round trip, so nothing to redirect to.
                                authStatus.value = tr(
                                    "Enter a Long-Lived Access Token below and check the connection.",
                                    "Р’РІРµРґРёС‚Рµ Long-Lived Access Token РЅРёР¶Рµ Рё РїСЂРѕРІРµСЂСЊС‚Рµ РїРѕРґРєР»СЋС‡РµРЅРёРµ.")
                            },
                            onCancel = { },
                            onLogout = { localOnly ->
                                container.connectionStore.clear()
                                savedConnection.value = null
                                container.dashboardEvents.connectionChanged()
                                authStatus.value = tr("Home Assistant disconnected. Widget settings kept.", "Home Assistant РѕС‚РєР»СЋС‡С‘РЅ. РќР°СЃС‚СЂРѕР№РєРё РІРёРґР¶РµС‚РѕРІ СЃРѕС…СЂР°РЅРµРЅС‹.")
                            },
                            onCheck = {
                                val connection = container.connectionStore.load() ?: error("Home Assistant not configured")
                                container.client.testConnection(connection)
                                savedConnection.value = container.connectionStore.load()
                                authStatus.value = ""
                            },
                            onDiscovered = { input ->
                                val current = container.connectionStore.load() ?: error("Home Assistant not configured")
                                withContext(Dispatchers.IO) {
                                    val token = container.accessTokens.token(current)
                                    val inspected = container.nativeServer.acceptDiscovered(current.copy(token = token), input, userConfirmed = true)
                                    container.connectionStore.updateMetadata(current, inspected.server)
                                }
                                container.connections.networkChanged()
                                savedConnection.value = container.connectionStore.load()
                                authStatus.value = tr("Local fallback saved", "Р›РѕРєР°Р»СЊРЅС‹Р№ СЂРµР·РµСЂРІРЅС‹Р№ Р°РґСЂРµСЃ СЃРѕС…СЂР°РЅС‘РЅ")
                            },
                            onExternal = { input ->
                                val url = OAuthPolicy.normalizeUrl(input)
                                require(url.startsWith("https://")) { "Р”Р»СЏ СѓРґР°Р»С‘РЅРЅРѕРіРѕ РґРѕСЃС‚СѓРїР° РЅСѓР¶РµРЅ HTTPS / Remote access requires HTTPS" }
                                val current = container.connectionStore.load() ?: error("Home Assistant not configured")
                                withContext(Dispatchers.IO) {
                                    val token = container.accessTokens.token(current)
                                    val inspected = container.nativeServer.inspect(current.copy(token = token), url)
                                    container.connectionStore.updateMetadata(current, inspected.server.copy(routes =
                                        (listOf(ServerRoute(url, RouteKind.EXTERNAL)) + inspected.server.routes).distinctBy { it.url }))
                                }
                                container.connections.networkChanged()
                                savedConnection.value = container.connectionStore.load()
                                authStatus.value = tr("Remote address verified and saved", "Р’РЅРµС€РЅРёР№ Р°РґСЂРµСЃ РїСЂРѕРІРµСЂРµРЅ Рё СЃРѕС…СЂР°РЅС‘РЅ")
                            },
                        )
                    },
                    realtimeGranted = realtimeGranted.value,
                    dashboards = container.dashboards.all().map { it.appWidgetId to dashboardLabel(it.appWidgetId, container.dashboards.get(it.appWidgetId)) },
                    onOpenDashboardSettings = { widgetId ->
                        startActivity(
                            Intent(this, DashboardWidgetConfigActivity::class.java)
                                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                                .putExtra(DashboardWidgetConfigActivity.EXTRA_IN_APP_SETTINGS, true),
                        )
                    },
                    onEnableRealtime = {
                        runCatching { startActivity(RealtimeNotificationAccess.settingsIntent(this)) }
                            .onFailure { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    },
                    onConnect = { url, token ->
                        val previous = container.connectionStore.load()
                        val normalized = OAuthPolicy.normalizeUrl(url)
                        require(previous == null || previous.baseUrl == normalized) { "РЎРЅР°С‡Р°Р»Р° РѕС‚РєР»СЋС‡РёС‚Рµ РїСЂРµР¶РЅРёР№ СЃРµСЂРІРµСЂ / Disconnect the previous server first" }
                        val effectiveToken = token.ifBlank {
                            container.connectionStore.load()?.token.orEmpty()
                        }
                        val connection = if (token.isBlank() && previous != null) previous else HomeAssistantConnection(normalized, effectiveToken)
                        container.client.testConnection(connection)
                        container.connectionStore.save(connection.baseUrl, connection.token)
                        savedConnection.value = container.connectionStore.load()
                        container.dashboardEvents.connectionChanged()
                        container.client.getEntities(connection).size
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        savedConnection.value = appContainer.connectionStore.load()
        val granted = RealtimeNotificationAccess.isGranted(this)
        realtimeGranted.value = granted
        Log.i(
            "HAWidgetRealtime",
            "NLS_PERMISSION_STATE processStartId=${com.danila.hacustomwidgets.dashboard.DashboardDiagnostics.processStartId} " +
                "granted=$granted source=ACTIVITY_RESUME monotonicMs=${SystemClock.elapsedRealtime()}",
        )
        appContainer.dashboardEvents.ensureStarted("ACTIVITY_RESUME")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectionScreen(
    initialUrl: String,
    hasStoredToken: Boolean,
    authPanel: @Composable (@Composable () -> Unit) -> Unit,
    realtimeGranted: Boolean,
    dashboards: List<Pair<Int, String>>,
    onOpenDashboardSettings: (Int) -> Unit,
    onEnableRealtime: () -> Unit,
    onConnect: suspend (String, String) -> Int,
) {
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }
    var token by remember { mutableStateOf("") }
    var status by remember {
        mutableStateOf(if (hasStoredToken) tr("Connection saved. You can add a widget.", "РџРѕРґРєР»СЋС‡РµРЅРёРµ СЃРѕС…СЂР°РЅРµРЅРѕ. РњРѕР¶РЅРѕ РґРѕР±Р°РІРёС‚СЊ РІРёРґР¶РµС‚.") else tr("Connection is not configured yet", "РџРѕРґРєР»СЋС‡РµРЅРёРµ РµС‰С‘ РЅРµ РЅР°СЃС‚СЂРѕРµРЅРѕ"))
    }
    var busy by remember { mutableStateOf(false) }
    var explainRealtime by remember { mutableStateOf(false) }
    var chooseDashboard by remember { mutableStateOf(false) }
    var showSupport by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    if (showAbout) AboutDialog(onDismiss = { showAbout = false })
    val scope = rememberCoroutineScope()

    Scaffold(topBar = { TopAppBar(
        title = { Text("HA Custom Widgets") },
        actions = {
            IconButton(onClick = { showAbout = true }) { Icon(Icons.Default.Info, contentDescription = tr("About", "Рћ РїСЂРёР»РѕР¶РµРЅРёРё")) }
            TextButton(onClick = { showSupport = true }) {
                Text(tr("Tips", "РџРѕРґРґРµСЂР¶Р°С‚СЊ"))
            }
            IconButton(onClick = {
                when (val destination = DashboardSettingsLaunchPolicy.resolve(dashboards.map { it.first })) {
                    DashboardSettingsDestination.Empty -> chooseDashboard = true
                    is DashboardSettingsDestination.Direct -> onOpenDashboardSettings(destination.appWidgetId)
                    is DashboardSettingsDestination.Choose -> chooseDashboard = true
                }
            }) { Icon(Icons.Default.Settings, contentDescription = "РќР°СЃС‚СЂРѕР№РєРё Dashboard") }
        },
    ) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(tr("Home Assistant connection", "РџРѕРґРєР»СЋС‡РµРЅРёРµ Рє Home Assistant"), style = MaterialTheme.typography.headlineSmall)
            authPanel {
            Text(
                tr("Enter an external or local server address and a Long-Lived Access Token. The token is encrypted with Android Keystore and is never stored in source code.",
                    "Р’РІРµРґРёС‚Рµ РІРЅРµС€РЅРёР№ РёР»Рё Р»РѕРєР°Р»СЊРЅС‹Р№ Р°РґСЂРµСЃ СЃРµСЂРІРµСЂР° Рё Long-Lived Access Token. РўРѕРєРµРЅ С€РёС„СЂСѓРµС‚СЃСЏ РєР»СЋС‡РѕРј Android Keystore Рё РЅРµ Р·Р°РїРёСЃС‹РІР°РµС‚СЃСЏ РІ РёСЃС…РѕРґРЅС‹Р№ РєРѕРґ."),
            )
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(tr("Home Assistant address", "РђРґСЂРµСЃ Home Assistant")) },
                placeholder = { Text("https://home.example.com") },
                singleLine = true,
            )
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (hasStoredToken) tr("New token (leave blank to keep current)", "РќРѕРІС‹Р№ С‚РѕРєРµРЅ (РѕСЃС‚Р°РІСЊС‚Рµ РїСѓСЃС‚С‹Рј, С‡С‚РѕР±С‹ СЃРѕС…СЂР°РЅРёС‚СЊ С‚РµРєСѓС‰РёР№)") else "Long-Lived Access Token") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
            )
            Button(
                enabled = !busy && url.isNotBlank() && (token.isNotBlank() || hasStoredToken),
                onClick = {
                    scope.launch {
                        busy = true
                        status = tr("Checking connectionвЂ¦", "РџСЂРѕРІРµСЂСЏСЋ РїРѕРґРєР»СЋС‡РµРЅРёРµвЂ¦")
                        status = runCatching { onConnect(url, token) }
                            .fold(
                                onSuccess = { tr("Connected. Available entities: $it", "РџРѕРґРєР»СЋС‡РµРЅРѕ. Р”РѕСЃС‚СѓРїРЅРѕ СЃСѓС‰РЅРѕСЃС‚РµР№: $it") },
                                onFailure = { tr("Error: ${it.message ?: "connection failed"}", "РћС€РёР±РєР°: ${it.message ?: "РЅРµ СѓРґР°Р»РѕСЃСЊ РїРѕРґРєР»СЋС‡РёС‚СЊСЃСЏ"}") },
                            )
                        busy = false
                    }
                },
            ) { Text(if (busy) tr("Please waitвЂ¦", "РџРѕРґРѕР¶РґРёС‚РµвЂ¦") else tr("Check and save", "РџСЂРѕРІРµСЂРёС‚СЊ Рё СЃРѕС…СЂР°РЅРёС‚СЊ")) }

            Card(modifier = Modifier.fillMaxWidth()) {
                Text(status, modifier = Modifier.padding(16.dp))
            }
            }
            Text(tr("Real-time updates", "Real-time РѕР±РЅРѕРІР»РµРЅРёСЏ"), style = MaterialTheme.typography.titleMedium)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(if (realtimeGranted) tr("Real-time: Enabled", "Real-time: Р’РєР»СЋС‡РµРЅРѕ") else tr("Real-time: Disabled", "Real-time: Р’С‹РєР»СЋС‡РµРЅРѕ"))
                    Text(
                        if (realtimeGranted) {
                            tr("Android allows the widget update channel to run in the background.", "Android РїРѕРґРґРµСЂР¶РёРІР°РµС‚ С„РѕРЅРѕРІСѓСЋ СЂР°Р±РѕС‚Сѓ РєР°РЅР°Р»Р° РѕР±РЅРѕРІР»РµРЅРёР№ РІРёРґР¶РµС‚РѕРІ.")
                        } else {
                            tr("Without system access, external changes update on a best-effort basis and through Refresh.", "Р‘РµР· СЃРёСЃС‚РµРјРЅРѕРіРѕ РґРѕСЃС‚СѓРїР° РІРЅРµС€РЅРёРµ РёР·РјРµРЅРµРЅРёСЏ РѕР±РЅРѕРІР»СЏСЋС‚СЃСЏ РІ СЂРµР¶РёРјРµ best-effort Рё С‡РµСЂРµР· Refresh.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (!realtimeGranted) {
                        Button(onClick = { explainRealtime = true }) { Text(tr("Enable Real-time", "Р’РєР»СЋС‡РёС‚СЊ Real-time")) }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(tr("How to add a widget", "РљР°Рє РґРѕР±Р°РІРёС‚СЊ РІРёРґР¶РµС‚"), style = MaterialTheme.typography.titleMedium)
            Text(tr("1. Touch and hold an empty area on the Home screen.\n2. Open Widgets.\n3. Find HA Custom Widgets.\n4. Drag HA Dashboard to the Home screen and configure it.", "1. РЈРґРµСЂР¶РёРІР°Р№С‚Рµ РїСѓСЃС‚РѕРµ РјРµСЃС‚Рѕ РЅР° РґРѕРјР°С€РЅРµРј СЌРєСЂР°РЅРµ.\n2. РћС‚РєСЂРѕР№С‚Рµ В«Р’РёРґР¶РµС‚С‹В».\n3. РќР°Р№РґРёС‚Рµ HA Custom Widgets.\n4. РџРµСЂРµС‚Р°С‰РёС‚Рµ В«HA DashboardВ» РЅР° РґРѕРјР°С€РЅРёР№ СЌРєСЂР°РЅ Рё РЅР°СЃС‚СЂРѕР№С‚Рµ РµРіРѕ."))
            Text(
                tr("HTTPS is preferred for security. HTTP remains available for local Home Assistant addresses.", "Р”Р»СЏ Р±РµР·РѕРїР°СЃРЅРѕСЃС‚Рё РїСЂРµРґРїРѕС‡С‚РёС‚РµР»РµРЅ HTTPS. HTTP РѕСЃС‚Р°РІР»РµРЅ РґРѕСЃС‚СѓРїРЅС‹Рј РґР»СЏ Р»РѕРєР°Р»СЊРЅС‹С… Р°РґСЂРµСЃРѕРІ Home Assistant."),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = tr("Version ${BuildConfig.VERSION_NAME}", "Р’РµСЂСЃРёСЏ ${BuildConfig.VERSION_NAME}"),
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
            )
        }
    }
    if (explainRealtime) {
        AlertDialog(
            onDismissRequest = { explainRealtime = false },
            title = { Text(tr("Real-time updates", "Real-time РѕР±РЅРѕРІР»РµРЅРёСЏ")) },
            text = {
                Text(
                    tr("For real-time widget updates, Android must allow background operation. This uses Notification accessвЂ”the same approach as the official Home Assistant app for real-time widgets. HA Custom Widgets does not read or use your notification contents.", "Р”Р»СЏ РѕР±РЅРѕРІР»РµРЅРёСЏ РІРёРґР¶РµС‚РѕРІ РІ СЂРµР°Р»СЊРЅРѕРј РІСЂРµРјРµРЅРё Android РґРѕР»Р¶РµРЅ РїРѕРґРґРµСЂР¶РёРІР°С‚СЊ " +
                        "С„РѕРЅРѕРІСѓСЋ СЂР°Р±РѕС‚Сѓ РїСЂРёР»РѕР¶РµРЅРёСЏ. Р”Р»СЏ СЌС‚РѕРіРѕ РёСЃРїРѕР»СЊР·СѓРµС‚СЃСЏ СЃРёСЃС‚РµРјРЅС‹Р№ РґРѕСЃС‚СѓРї " +
                        "Notification access вЂ” С‚РѕС‚ Р¶Рµ РїСЂРёРЅС†РёРї РїСЂРёРјРµРЅСЏРµС‚ РѕС„РёС†РёР°Р»СЊРЅРѕРµ РїСЂРёР»РѕР¶РµРЅРёРµ " +
                        "Home Assistant РґР»СЏ Real-time widgets. HA Custom Widgets РЅРµ С‡РёС‚Р°РµС‚ Рё " +
                        "РЅРµ РёСЃРїРѕР»СЊР·СѓРµС‚ СЃРѕРґРµСЂР¶РёРјРѕРµ РІР°С€РёС… СѓРІРµРґРѕРјР»РµРЅРёР№."),
                )
            },
            confirmButton = {
                Button(onClick = { explainRealtime = false; onEnableRealtime() }) {
                    Text(tr("Open settings", "РћС‚РєСЂС‹С‚СЊ РЅР°СЃС‚СЂРѕР№РєРё"))
                }
            },
            dismissButton = {
                Button(onClick = { explainRealtime = false }) { Text(tr("Cancel", "РћС‚РјРµРЅР°")) }
            },
        )
    }
    if (chooseDashboard) {
        AlertDialog(
            onDismissRequest = { chooseDashboard = false },
            title = { Text(if (dashboards.isEmpty()) tr("Dashboard not found", "Dashboard РЅРµ РЅР°Р№РґРµРЅ") else tr("Choose Dashboard", "Р’С‹Р±РµСЂРёС‚Рµ Dashboard")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (dashboards.isEmpty()) Text(tr("Add HA Dashboard to the Home screen, then open settings again.", "Р”РѕР±Р°РІСЊС‚Рµ HA Dashboard РЅР° РґРѕРјР°С€РЅРёР№ СЌРєСЂР°РЅ, Р·Р°С‚РµРј РѕС‚РєСЂРѕР№С‚Рµ РЅР°СЃС‚СЂРѕР№РєРё СЃРЅРѕРІР°."))
                    dashboards.forEach { (id, label) ->
                        TextButton(onClick = { chooseDashboard = false; onOpenDashboardSettings(id) }) {
                            Text("$label В· widget $id")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { chooseDashboard = false }) { Text(tr("Close", "Р—Р°РєСЂС‹С‚СЊ")) } },
        )
    }
    if (showSupport) SupportDialog(onDismiss = { showSupport = false })
}

@Composable
internal fun SupportDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val bep20 = "0xe7FA8d9608d50e1B7C645D8185473BCE3A3c14Df"
    val ton = "UQB2SAZRVJZIHu7hpNSIYHKUPhn_frtrlHITFw6CbQKrNk9c"
    val cloudTips: @Composable () -> Unit = {
        Text("CloudTips", style = MaterialTheme.typography.titleMedium)
        Button(
            onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://pay.cloudtips.ru/p/ab27592e"))) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tr("Open CloudTips", "РћС‚РєСЂС‹С‚СЊ CloudTips")) }
    }
    val crypto: @Composable () -> Unit = {
        CryptoAddress("USDT В· BEP-20", bep20, clipboard::setText)
        CryptoAddress("USDT В· TON", ton, clipboard::setText)
        Text(
            tr(
                "Send only USDT using the exact network shown. Sending another asset or network may permanently lose funds.",
                "РћС‚РїСЂР°РІР»СЏР№С‚Рµ С‚РѕР»СЊРєРѕ USDT РІ С‚РѕС‡РЅРѕ СѓРєР°Р·Р°РЅРЅРѕР№ СЃРµС‚Рё. Р”СЂСѓРіР°СЏ РјРѕРЅРµС‚Р° РёР»Рё СЃРµС‚СЊ РјРѕР¶РµС‚ РїСЂРёРІРµСЃС‚Рё Рє Р±РµР·РІРѕР·РІСЂР°С‚РЅРѕР№ РїРѕС‚РµСЂРµ СЃСЂРµРґСЃС‚РІ.",
            ),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Support development", "РџРѕРґРґРµСЂР¶Р°С‚СЊ СЂР°Р·СЂР°Р±РѕС‚РєСѓ")) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isRussianUi()) { cloudTips(); crypto() } else { crypto(); cloudTips() }
                Text(
                    tr(
                        "Support is voluntary and is not payment for goods, services, or additional features.",
                        "РџРµСЂРµРІРѕРґ РґРѕР±СЂРѕРІРѕР»СЊРЅС‹Р№ Рё РЅРµ СЏРІР»СЏРµС‚СЃСЏ РѕРїР»Р°С‚РѕР№ С‚РѕРІР°СЂРѕРІ, СѓСЃР»СѓРі РёР»Рё РґРѕРїРѕР»РЅРёС‚РµР»СЊРЅС‹С… С„СѓРЅРєС†РёР№.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close", "Р—Р°РєСЂС‹С‚СЊ")) } },
    )
}

@Composable
private fun CryptoAddress(label: String, address: String, copy: (AnnotatedString) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Image(
            bitmap = remember(address) { qrBitmap(address).asImageBitmap() },
            contentDescription = "$label QR",
            modifier = Modifier.size(144.dp),
        )
        Text(address, style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { copy(AnnotatedString(address)) }) { Text(tr("Copy address", "РљРѕРїРёСЂРѕРІР°С‚СЊ Р°РґСЂРµСЃ")) }
    }
}

private fun qrBitmap(value: String): Bitmap {
    val matrix = MultiFormatWriter().encode(value, BarcodeFormat.QR_CODE, 512, 512)
    val pixels = IntArray(matrix.width * matrix.height)
    for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
        pixels[y * matrix.width + x] = if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
    }
}

private fun dashboardLabel(id: Int, state: com.danila.hacustomwidgets.dashboard.DashboardState?): String =
    state?.selectedTab?.name?.let { "HA Dashboard В· $it" } ?: "HA Dashboard #$id"
