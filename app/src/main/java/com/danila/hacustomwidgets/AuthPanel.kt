package com.danila.hacustomwidgets

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.danila.hacustomwidgets.data.security.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun AuthPanel(
    connection: HomeAssistantConnection?,
    status: String,
    discovery: HomeAssistantDiscovery,
    legacyContent: @Composable () -> Unit,
    onLogin: suspend (String) -> Unit,
    onCancel: () -> Unit,
    onLogout: suspend (Boolean) -> Unit,
    onCheck: suspend () -> Unit,
    onExternal: suspend (String) -> Unit,
    onDiscovered: suspend (String) -> Unit,
) {
    var scan by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var servers by remember { mutableStateOf(emptyList<DiscoveredServer>()) }
    var manual by remember { mutableStateOf(false) }
    var address by remember(connection?.baseUrl) { mutableStateOf(connection?.baseUrl.orEmpty()) }
    var external by remember { mutableStateOf("") }
    var advanced by remember { mutableStateOf(false) }
    var diagnostics by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var httpLogin by remember { mutableStateOf<String?>(null) }
    var localAddress by remember { mutableStateOf("") }
    var confirmLocal by remember { mutableStateOf(false) }
    var logout by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun action(block: suspend () -> Unit) { scope.launch {
        busy = true
        try { block(); message = "" }
        catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            message = error.message ?: tr("Connection failed", "РќРµ СѓРґР°Р»РѕСЃСЊ РїРѕРґРєР»СЋС‡РёС‚СЊСЃСЏ")
        } finally { busy = false }
    } }
    // The only supported sign-in is a Long-Lived Access Token: it is not tied to a redirect
    // callback, works on every supported Android version and never leaves the device.
    fun login(url: String) = action { onLogin(url) }
    LaunchedEffect(scan, connection == null) {
        if (connection == null || scan > 0) {
            searching = true; servers = emptyList()
            try { withTimeoutOrNull(12_000) { discovery.discover().collect { servers = it } } }
            finally { searching = false }
        }
    }
    if (connection == null) {
        Text(if (searching) tr("Searching for Home AssistantвЂ¦", "РџРѕРёСЃРє Home AssistantвЂ¦")
            else if (servers.isEmpty()) tr("Home Assistant was not found automatically", "РќРµ СѓРґР°Р»РѕСЃСЊ РЅР°Р№С‚Рё Home Assistant Р°РІС‚РѕРјР°С‚РёС‡РµСЃРєРё")
            else tr("Choose your Home Assistant", "Р’С‹Р±РµСЂРёС‚Рµ СЃРІРѕР№ Home Assistant"))
        servers.forEach { server -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
            Text(server.name); Text(server.url, style = MaterialTheme.typography.bodySmall)
            Button(enabled = !busy, onClick = { login(server.url) }) { Text(tr("Connect", "РџРѕРґРєР»СЋС‡РёС‚СЊСЃСЏ")) }
        } } }
        TextButton(enabled = !busy && !searching, onClick = { scan++ }) { Text(tr("Search again", "РџРѕРІС‚РѕСЂРёС‚СЊ РїРѕРёСЃРє")) }
        TextButton(onClick = { manual = !manual }) { Text(tr("Enter address manually", "Р’РІРµСЃС‚Рё Р°РґСЂРµСЃ РІСЂСѓС‡РЅСѓСЋ")) }
    } else {
        Text(tr("Home Assistant connected", "Home Assistant РїРѕРґРєР»СЋС‡С‘РЅ"), style = MaterialTheme.typography.titleMedium)
        val current = connection.server.routes.firstOrNull { it.url == connection.server.lastWorkingUrl }
        Text(when (current?.kind) {
            RouteKind.EXTERNAL, RouteKind.CLOUD -> tr("Currently using: remote connection", "РЎРµР№С‡Р°СЃ РёСЃРїРѕР»СЊР·СѓРµС‚СЃСЏ: СѓРґР°Р»С‘РЅРЅРѕРµ РїРѕРґРєР»СЋС‡РµРЅРёРµ")
            RouteKind.INTERNAL, RouteKind.DISCOVERED -> tr("Currently using: local network", "РЎРµР№С‡Р°СЃ РёСЃРїРѕР»СЊР·СѓРµС‚СЃСЏ: Р»РѕРєР°Р»СЊРЅР°СЏ СЃРµС‚СЊ")
            null -> tr("Connection mode will appear after a successful check", "Р РµР¶РёРј РїРѕРґРєР»СЋС‡РµРЅРёСЏ РїРѕСЏРІРёС‚СЃСЏ РїРѕСЃР»Рµ СѓСЃРїРµС€РЅРѕР№ РїСЂРѕРІРµСЂРєРё")
        })
        TextButton(enabled = !busy, onClick = { action { onCheck() } }) { Text(tr("Check connection", "РџСЂРѕРІРµСЂРёС‚СЊ РїРѕРґРєР»СЋС‡РµРЅРёРµ")) }
        TextButton(onClick = { diagnostics = !diagnostics }) { Text(tr("Connection diagnostics", "Р”РёР°РіРЅРѕСЃС‚РёРєР° РїРѕРґРєР»СЋС‡РµРЅРёСЏ")) }
        if (diagnostics) {
            val current = connection.server.routes.firstOrNull { it.url == connection.server.lastWorkingUrl }
            Text(tr("Last working route", "РџРѕСЃР»РµРґРЅРёР№ СЂР°Р±РѕС‡РёР№ РјР°СЂС€СЂСѓС‚") + ": " + when (current?.kind) {
                RouteKind.CLOUD -> "Home Assistant Cloud"
                RouteKind.EXTERNAL -> tr("Remote", "РЈРґР°Р»С‘РЅРЅС‹Р№")
                RouteKind.INTERNAL -> tr("Local", "Р›РѕРєР°Р»СЊРЅС‹Р№")
                else -> tr("Initial address", "РџРµСЂРІРѕРЅР°С‡Р°Р»СЊРЅС‹Р№ Р°РґСЂРµСЃ")
            })
            connection.server.routes.forEach { Text("${it.kind}: ${it.url}", style = MaterialTheme.typography.bodySmall) }
            Text(tr("Last successful connection: ", "РџРѕСЃР»РµРґРЅРµРµ СѓСЃРїРµС€РЅРѕРµ РїРѕРґРєР»СЋС‡РµРЅРёРµ: ") +
                if (connection.server.lastSuccessAt > 0) java.text.DateFormat.getDateTimeInstance().format(java.util.Date(connection.server.lastSuccessAt)) else "вЂ”")
            Text(tr("Known addresses are not a live availability check.", "РЎРїРёСЃРѕРє Р°РґСЂРµСЃРѕРІ РЅРµ РѕР·РЅР°С‡Р°РµС‚, С‡С‚Рѕ РєР°Р¶РґС‹Р№ РёР· РЅРёС… СЃРµР№С‡Р°СЃ РґРѕСЃС‚СѓРїРµРЅ."))
        }
        TextButton(enabled = !busy, onClick = { logout = true }) { Text(tr("Disconnect Home Assistant", "РћС‚РєР»СЋС‡РёС‚СЊ Home Assistant")) }
    }
    TextButton(onClick = { advanced = !advanced }) { Text(tr("Advanced", "Р”РѕРїРѕР»РЅРёС‚РµР»СЊРЅРѕ")) }
    if (advanced) {
        if (connection != null) {
        if (connection.server.routes.none { it.kind == RouteKind.EXTERNAL || it.kind == RouteKind.CLOUD }) {
            Text(tr("Home Assistant did not provide a remote address.", "Home Assistant РЅРµ СЃРѕРѕР±С‰РёР» РІРЅРµС€РЅРёР№ Р°РґСЂРµСЃ."))
            OutlinedTextField(external, { external = it }, label = { Text(tr("External HTTPS address", "Р’РЅРµС€РЅРёР№ HTTPS-Р°РґСЂРµСЃ")) }, singleLine = true)
            TextButton(enabled = !busy && external.isNotBlank(), onClick = { action { onExternal(external) } }) { Text(tr("Save remote access", "РЎРѕС…СЂР°РЅРёС‚СЊ СѓРґР°Р»С‘РЅРЅС‹Р№ РґРѕСЃС‚СѓРї")) }
            TextButton(onClick = { message = tr("Local network only", "Р Р°Р±РѕС‚Р° С‚РѕР»СЊРєРѕ РІ Р»РѕРєР°Р»СЊРЅРѕР№ СЃРµС‚Рё") }) { Text(tr("Local network only", "РўРѕР»СЊРєРѕ Р»РѕРєР°Р»СЊРЅР°СЏ СЃРµС‚СЊ")) }
        }
        OutlinedTextField(localAddress, { localAddress = it }, label = { Text(tr("Local fallback address", "Р›РѕРєР°Р»СЊРЅС‹Р№ СЂРµР·РµСЂРІРЅС‹Р№ Р°РґСЂРµСЃ")) }, singleLine = true)
        TextButton(enabled = !busy && localAddress.isNotBlank(), onClick = { confirmLocal = true }) {
            Text(tr("Add local fallback", "Р”РѕР±Р°РІРёС‚СЊ Р»РѕРєР°Р»СЊРЅС‹Р№ СЂРµР·РµСЂРІРЅС‹Р№ Р°РґСЂРµСЃ"))
        }
        }
        legacyContent()
    }
    if (manual && connection == null) {
        OutlinedTextField(address, { address = it }, label = { Text(tr("Home Assistant address", "РђРґСЂРµСЃ Home Assistant")) }, singleLine = true)
        Button(enabled = !busy && address.isNotBlank(), onClick = { login(address) }) { Text(tr("Connect", "РџРѕРґРєР»СЋС‡РёС‚СЊСЃСЏ")) }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (status.isNotBlank()) Text(status)
    if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
    if (httpLogin != null) AlertDialog(onDismissRequest = { httpLogin = null },
        title = { Text(tr("Unencrypted local connection", "РќРµР·Р°С€РёС„СЂРѕРІР°РЅРЅРѕРµ Р»РѕРєР°Р»СЊРЅРѕРµ РїРѕРґРєР»СЋС‡РµРЅРёРµ")) },
        text = { Text(tr("HTTP sends the access token over the network unencrypted. Continue only on a trusted network, or use HTTPS.",
            "HTTP РїРµСЂРµРґР°С‘С‚ С‚РѕРєРµРЅ РґРѕСЃС‚СѓРїР° РїРѕ СЃРµС‚Рё Р±РµР· С€РёС„СЂРѕРІР°РЅРёСЏ. РџСЂРѕРґРѕР»Р¶Р°Р№С‚Рµ С‚РѕР»СЊРєРѕ РІ РґРѕРІРµСЂРµРЅРЅРѕР№ СЃРµС‚Рё РёР»Рё РёСЃРїРѕР»СЊР·СѓР№С‚Рµ HTTPS.")) },
        confirmButton = { TextButton(onClick = { httpLogin = null }) { Text(tr("Close", "РџРѕРЅСЏС‚РЅРѕ")) } })
    if (confirmLocal) AlertDialog(onDismissRequest = { confirmLocal = false },
        title = { Text(tr("Trust this Home Assistant address?", "Р”РѕРІРµСЂСЏС‚СЊ СЌС‚РѕРјСѓ Р°РґСЂРµСЃСѓ Home Assistant?")) },
        text = { Text(tr("Confirm that $localAddress belongs to the same Home Assistant. Your saved access will be sent there. HTTP exposes it on the local network. An address advertised by discovery alone is not proof.",
            "РџРѕРґС‚РІРµСЂРґРёС‚Рµ, С‡С‚Рѕ $localAddress РїСЂРёРЅР°РґР»РµР¶РёС‚ С‚РѕРјСѓ Р¶Рµ Home Assistant. РќР° СЌС‚РѕС‚ Р°РґСЂРµСЃ Р±СѓРґРµС‚ РѕС‚РїСЂР°РІР»РµРЅ СЃРѕС…СЂР°РЅС‘РЅРЅС‹Р№ РґРѕСЃС‚СѓРї. HTTP РїРµСЂРµРґР°С‘С‚ РµРіРѕ РѕС‚РєСЂС‹С‚Рѕ РІ Р»РѕРєР°Р»СЊРЅРѕР№ СЃРµС‚Рё. РћРґРЅРѕРіРѕ РѕР±РЅР°СЂСѓР¶РµРЅРёСЏ Р°РґСЂРµСЃР° РЅРµРґРѕСЃС‚Р°С‚РѕС‡РЅРѕ РґР»СЏ РїСЂРѕРІРµСЂРєРё.")) },
        confirmButton = { TextButton(onClick = { confirmLocal = false; action { onDiscovered(localAddress) } }) { Text(tr("Trust and check", "Р”РѕРІРµСЂСЏС‚СЊ Рё РїСЂРѕРІРµСЂРёС‚СЊ")) } },
        dismissButton = { TextButton(onClick = { confirmLocal = false }) { Text(tr("Cancel", "РћС‚РјРµРЅР°")) } })
    if (logout) AlertDialog(onDismissRequest = { logout = false },
        title = { Text(tr("Disconnect Home Assistant?", "РћС‚РєР»СЋС‡РёС‚СЊ Home Assistant?")) },
        text = { Text(tr("Widget settings stay on this device. A Long-Lived Access Token keeps working on the Home Assistant side until you revoke it in your HA profile.",
            "РќР°СЃС‚СЂРѕР№РєРё РІРёРґР¶РµС‚РѕРІ РѕСЃС‚Р°РЅСѓС‚СЃСЏ РЅР° СѓСЃС‚СЂРѕР№СЃС‚РІРµ. Long-Lived Access Token РїСЂРѕРґРѕР»Р¶РёС‚ РґРµР№СЃС‚РІРѕРІР°С‚СЊ РЅР° СЃС‚РѕСЂРѕРЅРµ Home Assistant, РїРѕРєР° РІС‹ РЅРµ РѕС‚Р·РѕРІС‘С‚Рµ РµРіРѕ РІ РїСЂРѕС„РёР»Рµ HA.")) },
        confirmButton = { TextButton(onClick = { logout = false; action { onLogout(false) } }) { Text(tr("Disconnect", "РћС‚РєР»СЋС‡РёС‚СЊ")) } },
        dismissButton = { Column {
            TextButton(onClick = { logout = false; action { onLogout(true) } }) { Text(tr("Remove locally only", "РЈРґР°Р»РёС‚СЊ С‚РѕР»СЊРєРѕ Р»РѕРєР°Р»СЊРЅРѕ")) }
            TextButton(onClick = { logout = false }) { Text(tr("Cancel", "РћС‚РјРµРЅР°")) }
        } })
}
