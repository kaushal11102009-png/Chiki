package com.chiki.apikeychecker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalClipboardManager
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Blue = Color(0xFF2678F5)
private val Mint = Color(0xFF63DFAE)
private val Ink = Color(0xFF111A32)
private val Pale = Color(0xFFF5F9FF)
private val CardBg = Color.White
private val Grad = Brush.horizontalGradient(listOf(Blue, Mint))
private val SoftGrad = Brush.verticalGradient(listOf(Color(0xFFE8F4FF), Pale))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val vault = SecureKeyStore(this)
        setContent { ChikiApp(vault) }
    }
}

@Composable
fun ChikiApp(vault: SecureKeyStore) {
    var tab by remember { mutableIntStateOf(0) }
    var page by remember { mutableStateOf("home") }
    var selected by remember { mutableStateOf<Provider?>(null) }
    var siteName by remember { mutableStateOf("") }
    var keyText by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<CheckResult?>(null) }
    var savedId by remember { mutableStateOf<String?>(null) }
    var showKey by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    androidx.activity.compose.BackHandler(page != "home" || tab != 0) {
        if (page != "home") page = "home" else tab = 0
    }

    val startAdd = {
        keyText = ""; siteName = ""; selected = null; savedId = null; showKey = false; result = null; page = "enter"; tab = 0
    }

    fun doCheck(provider: Provider, key: String, id: String? = null) {
        if (busy) return
        busy = true; result = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { ApiChecker.check(provider, key.trim()) }
            result = r
            if (id != null) vault.markRefreshed(id)
            busy = false
            page = "result"
            tab = 0
        }
    }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Blue, secondary = Mint, background = Pale, surface = CardBg
        )
    ) {
        Scaffold(
            containerColor = Pale,
            bottomBar = {
                if (page == "home" || page == "keys" || tab == 1 || tab == 3) {
                    NavigationBar(containerColor = CardBg, tonalElevation = 0.dp) {
                        val items = listOf(
                            Triple(0, "Home", Icons.Default.Home),
                            Triple(1, "History", Icons.Default.History),
                            Triple(2, "My Keys", Icons.Default.Key),
                            Triple(3, "Profile", Icons.Default.Person)
                        )
                        items.forEach { (i, label, icon) ->
                            NavigationBarItem(
                                selected = tab == i,
                                onClick = {
                                    tab = i
                                    page = when (i) {
                                        2 -> "keys"
                                        else -> "home"
                                    }
                                },
                                icon = { Icon(icon, null) },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when {
                    page == "enter" -> EnterScreen(
                        provider = selected,
                        onProvider = { selected = it },
                        key = keyText,
                        onKey = {
                            keyText = it
                            selected = detectProviderFromPrefix(it)
                            siteName = knownSite(it)
                        },
                        name = siteName,
                        onName = { siteName = it },
                        show = showKey,
                        onShow = { showKey = it },
                        busy = busy,
                        onCheck = { selected?.let { doCheck(it, keyText) } },
                        onSaveOther = {
                            vault.save(UUID.randomUUID().toString(), "other:" + siteName.trim(), keyText.trim())
                            keyText = ""; refresh++; page = "keys"; tab = 2
                        },
                        onBack = { page = "home"; tab = 0 }
                    )
                    page == "result" && selected != null -> ResultScreen(
                        provider = selected!!,
                        result = result,
                        onSave = {
                            val id = savedId ?: UUID.randomUUID().toString()
                            vault.save(id, selected!!.id, keyText.trim())
                            savedId = id; refresh++; page = "keys"; tab = 2
                        },
                        onRefresh = { selected?.let { doCheck(it, keyText, savedId) } },
                        onBack = { page = "home"; tab = 0 },
                        onAutoDetect = { page = "autodetect" }
                    )
                    page == "autodetect" -> AutoLogoScreen(
                        models = result?.models.orEmpty(),
                        onDone = { page = "result" },
                        onBack = { page = "result" }
                    )
                    page == "keys" || tab == 2 -> KeysScreen(
                        vault = vault,
                        refresh = refresh,
                        onCheck = { id, p, k ->
                            val target = Providers.all.firstOrNull { it.id == p }
                            if (target != null) {
                                selected = target; keyText = k; savedId = id
                                doCheck(target, k, id)
                            }
                        },
                        onDelete = { id -> vault.delete(id); refresh++ },
                        onAdd = startAdd
                    )
                    tab == 1 -> HistoryPlaceholder()
                    tab == 3 -> ProfilePlaceholder()
                    else -> HomeScreen(
                        onAdd = startAdd,
                        onProvider = { startAdd(); selected = it },
                        keyText = keyText,
                        onKeyChange = {
                            keyText = it
                            selected = detectProviderFromPrefix(it)
                        },
                        selected = selected,
                        onSelectProvider = { selected = it },
                        busy = busy,
                        onCheck = { selected?.let { doCheck(it, keyText) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChikiHeader(showBell: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.chiki_robot),
            contentDescription = "Chiki",
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text("Chiki", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            Text("API Key Checker", color = Color.Gray, fontSize = 12.sp)
        }
        Spacer(Modifier.weight(1f))
        if (showBell) {
            Icon(Icons.Default.NotificationsNone, null, tint = Ink, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun HomeScreen(
    onAdd: () -> Unit,
    onProvider: (Provider) -> Unit,
    keyText: String,
    onKeyChange: (String) -> Unit,
    selected: Provider?,
    onSelectProvider: (Provider) -> Unit,
    busy: Boolean,
    onCheck: () -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize().background(SoftGrad),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item { ChikiHeader() }
        item {
            Column(Modifier.padding(horizontal = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AssistChip(
                        onClick = {},
                        label = { Text("Secure", fontSize = 11.sp) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = Color(0xFFE8F5E9))
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("• Fast • Private", color = Blue, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    buildAnnotatedString {
                        append("Check your\n")
                        withStyle(SpanStyle(brush = Grad, fontWeight = FontWeight.ExtraBold)) { append("API keys") }
                        append("\nin seconds.")
                    },
                    fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold, color = Ink
                )
                Text(
                    "Validate API access using safe, read-only checks.",
                    color = Color.Gray, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        item {
            Card(
                Modifier.padding(18.dp).fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = CardBg),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Check an API Key", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(Modifier.weight(1f))
                        Text("GET only", color = Mint, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = onKeyChange,
                        placeholder = { Text("Paste your API key here…", color = Color.Gray) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        trailingIcon = {
                            IconButton(onClick = { }) {
                                Icon(Icons.Default.ContentPaste, null, tint = Blue)
                            }
                        }
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Providers.all.take(6).forEach { p ->
                            val sel = selected?.id == p.id
                            FilterChip(
                                selected = sel,
                                onClick = { onSelectProvider(p) },
                                label = { Text(p.label, fontSize = 12.sp) },
                                leadingIcon = {
                                    Box(
                                        Modifier.size(18.dp).background(if (sel) Blue else Pale, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(p.label.take(1), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else Blue)
                                    }
                                }
                            )
                        }
                        TextButton(onClick = onAdd) { Text("More…", fontSize = 12.sp) }
                    }
                    Spacer(Modifier.height(16.dp))
                    GradButton(
                        text = if (busy) "Checking…" else "Check My Key",
                        enabled = selected != null && keyText.isNotBlank() && !busy,
                        onClick = onCheck
                    )
                    Text(
                        "Save dabane par hi key phone mein rahegi.",
                        color = Color.Gray, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                FeaturePill(Icons.Default.Bolt, "Instant", "Real-time check")
                FeaturePill(Icons.Default.Shield, "Private", "Zero storage")
                FeaturePill(Icons.Default.BarChart, "Insights", "When available")
            }
        }
        item {
            Text(
                "Supported Providers",
                fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink,
                modifier = Modifier.padding(start = 18.dp, top = 22.dp, bottom = 10.dp)
            )
        }
        items(Providers.all) { p ->
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
                    .clickable { onProvider(p) },
                colors = CardDefaults.cardColors(containerColor = CardBg),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp).background(Pale, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(p.label.take(1), fontWeight = FontWeight.Bold, color = Blue, fontSize = 18.sp)
                    }
                    Text(p.label, Modifier.padding(start = 12.dp), fontWeight = FontWeight.SemiBold, color = Ink)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Default.ChevronRight, null, tint = Blue)
                }
            }
        }
        item {
            Text(
                "Usage, balance, plan & expiry only when the provider exposes them via a safe documented GET. Otherwise: Not Available.",
                color = Color.Gray, fontSize = 11.sp,
                modifier = Modifier.padding(18.dp)
            )
        }
    }
}

@Composable
private fun FeaturePill(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(42.dp).background(Pale, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = Blue, modifier = Modifier.size(20.dp)) }
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Ink)
        Text(sub, fontSize = 10.sp, color = Color.Gray)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EnterScreen(
    provider: Provider?,
    onProvider: (Provider) -> Unit,
    key: String,
    onKey: (String) -> Unit,
    name: String,
    onName: (String) -> Unit,
    show: Boolean,
    onShow: (Boolean) -> Unit,
    busy: Boolean,
    onCheck: () -> Unit,
    onSaveOther: () -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize().background(Pale),
        contentPadding = PaddingValues(horizontal = 18.dp, bottom = 28.dp)
    ) {
        item {
            Text("‹  Back", Modifier.clickable(onClick = onBack).padding(top = 16.dp), color = Blue, fontWeight = FontWeight.SemiBold)
            Text("Enter your\nAPI Key", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = Ink, modifier = Modifier.padding(top = 8.dp))
            Text(
                "Choose the exact provider first. Chiki will never test the key against other companies.",
                color = Color.Gray, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, bottom = 16.dp)
            )
        }
        item {
            Text("Provider", fontWeight = FontWeight.Bold, color = Ink)
            var expanded by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                OutlinedTextField(
                    value = provider?.label ?: "Pehchaan nahi hui / Other",
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                    shape = RoundedCornerShape(14.dp)
                )
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    Providers.all.forEach { p ->
                        DropdownMenuItem(
                            text = { Text(p.label) },
                            onClick = { onProvider(p); expanded = false }
                        )
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = key,
                onValueChange = onKey,
                label = { Text("Your API Key") },
                placeholder = { Text("Paste key here") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = if (show) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { onShow(!show) }) {
                        Icon(if (show) Icons.Default.VisibilityOff else Icons.Default.Visibility, null)
                    }
                },
                shape = RoundedCornerShape(14.dp)
            )
        }
        item {
            Spacer(Modifier.height(10.dp))
            if (provider != null) {
                Text("✓ ${provider.label}", color = Blue, fontWeight = FontWeight.Bold)
            } else if (key.isNotBlank()) {
                Text(
                    "Upar se company chuniye, ya website ka naam likh kar bina check kiye save kijiye.",
                    color = Color.Gray, fontSize = 12.sp
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = onName,
                    label = { Text("Website ka naam") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }
        item {
            Spacer(Modifier.height(18.dp))
            if (provider == null && name.isNotBlank()) {
                GradButton("Save: $name", key.isNotBlank(), onSaveOther)
            } else {
                GradButton(
                    if (busy) "Checking…" else "Scan API Key  →",
                    provider != null && key.isNotBlank() && !busy,
                    onCheck
                )
            }
            Text(
                "Safety: one selected provider • HTTPS • GET only • no chat/image/audio/POST calls.",
                color = Mint, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
}

@Composable
private fun ResultScreen(
    provider: Provider,
    result: CheckResult?,
    onSave: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onAutoDetect: () -> Unit
) {
    val valid = result?.valid == true
    LazyColumn(
        Modifier.fillMaxSize().background(Pale),
        contentPadding = PaddingValues(horizontal = 18.dp, bottom = 28.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("‹  Back", Modifier.clickable(onClick = onBack), color = Blue, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                if (valid) {
                    Surface(color = Color(0xFFE8F5E9), shape = RoundedCornerShape(20.dp)) {
                        Text("Valid", Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = Mint, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
            Text("Scan Result", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Ink, modifier = Modifier.padding(top = 8.dp))
        }
        item {
            Card(
                Modifier.fillMaxWidth().padding(top = 14.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = if (valid) Color(0xFFE8F8F0) else CardBg)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        if (valid) "✓  API Key is Valid" else "ⓘ  ${result?.status ?: "Not Available"}",
                        fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        color = if (valid) Mint else Ink
                    )
                    Text(
                        "${provider.label} • ${result?.detail ?: "Not Available"}",
                        color = Color.Gray, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
        item {
            Card(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CardBg)
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(44.dp).background(Pale, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(provider.label.take(1), fontWeight = FontWeight.Bold, color = Blue, fontSize = 20.sp)
                    }
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(provider.label, fontWeight = FontWeight.Bold, color = Ink)
                        Text("Provider", color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }
        }
        item {
            Text("Available Models", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Ink, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
        }
        if (result?.models?.isNotEmpty() == true) {
            items(result.models.take(12)) { model ->
                Card(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = CardBg)
                ) {
                    Text("•  $model", Modifier.padding(12.dp), color = Ink, fontSize = 14.sp)
                }
            }
            if (result.models.size > 12) {
                item { Text("+ ${result.models.size - 12} more", color = Color.Gray, fontSize = 12.sp) }
            }
        } else {
            item { Text("Not Available", color = Color.Gray, modifier = Modifier.padding(vertical = 8.dp)) }
        }
        item {
            Card(
                Modifier.fillMaxWidth().padding(top = 14.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CardBg)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val known = result?.metadata.orEmpty()
                    val fields = listOf(
                        "Plan", "Balance", "Total limit", "Used", "Remaining",
                        "Daily usage", "Weekly usage", "Monthly usage",
                        "Rate limit", "Created date", "Expiry date"
                    )
                    fields.forEach { label ->
                        Text("$label: ${known[label] ?: "Not Available"}", color = Ink, fontSize = 13.sp)
                    }
                    known.filterKeys { it !in fields }.forEach { (k, v) ->
                        Text("$k: $v", color = Ink, fontSize = 13.sp)
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GradButton("Refresh", true, onRefresh, modifier = Modifier.weight(1f))
                if (valid) {
                    OutlinedButton(
                        onClick = onSave,
                        modifier = Modifier.weight(1f).height(52.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) { Text("Save", fontWeight = FontWeight.Bold) }
                }
            }
            TextButton(onClick = onAutoDetect, modifier = Modifier.padding(top = 6.dp)) {
                Text("Auto Logo Detection →")
            }
        }
    }
}

@Composable
private fun AutoLogoScreen(models: List<String>, onDone: () -> Unit, onBack: () -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().background(Pale),
        contentPadding = PaddingValues(horizontal = 18.dp, bottom = 28.dp)
    ) {
        item {
            Text("‹  Back", Modifier.clickable(onClick = onBack).padding(top = 16.dp), color = Blue, fontWeight = FontWeight.SemiBold)
            Text("Auto model logo detection", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Ink, modifier = Modifier.padding(top = 8.dp))
            Text(
                "Logos are matched from key prefix and provider response. No extra network calls.",
                color = Color.Gray, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
            )
        }
        item {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F8F0))
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("${models.size} models found", fontWeight = FontWeight.Bold, color = Ink)
                    Text("Matched from this check only. No manual setup needed.", color = Color.Gray, fontSize = 12.sp)
                }
            }
        }
        items(models.take(15)) { m ->
            Card(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = CardBg)
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(36.dp).background(Pale, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(m.take(1).uppercase(), fontWeight = FontWeight.Bold, color = Blue)
                    }
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(m, fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 14.sp)
                        Text("Auto-matched", color = Mint, fontSize = 11.sp)
                    }
                    Icon(Icons.Default.CheckCircle, null, tint = Mint)
                }
            }
        }
        if (models.isEmpty()) {
            item { Text("Not Available", color = Color.Gray, modifier = Modifier.padding(vertical = 12.dp)) }
        }
        item {
            Spacer(Modifier.height(16.dp))
            GradButton("Done", true, onDone)
        }
    }
}

@Composable
private fun KeysScreen(
    vault: SecureKeyStore,
    refresh: Int,
    onCheck: (String, String, String) -> Unit,
    onDelete: (String) -> Unit,
    onAdd: () -> Unit
) {
    val ids = vault.ids().toList()
    val clipboard = LocalClipboardManager.current
    LazyColumn(
        Modifier.fillMaxSize().background(Pale),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item { ChikiHeader(showBell = false) }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Saved API Keys", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                    Text("${ids.size} keys • encrypted on this device", color = Color.Gray, fontSize = 13.sp)
                }
                Button(
                    onClick = onAdd,
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Blue)
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Key")
                }
            }
        }
        if (ids.isEmpty()) {
            item {
                Text("No saved keys yet.", color = Color.Gray, modifier = Modifier.padding(18.dp))
            }
        }
        items(ids) { id ->
            val pair = vault.read(id)
            var revealed by remember(id) { mutableStateOf(false) }
            val isOther = pair?.first?.startsWith("other:") == true
            val label = if (isOther) pair!!.first.removePrefix("other:")
            else Providers.all.firstOrNull { it.id == pair?.first }?.label ?: "Provider"
            Card(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CardBg)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(38.dp).background(Pale, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label.take(1), fontWeight = FontWeight.Bold, color = Blue)
                        }
                        Column(Modifier.padding(start = 10.dp).weight(1f)) {
                            Text(label, fontWeight = FontWeight.Bold, color = Ink)
                            Text(
                                if (revealed) pair?.second.orEmpty() else mask(pair?.second.orEmpty()),
                                color = Color.Gray, fontSize = 12.sp
                            )
                        }
                    }
                    Text(
                        "Last refreshed: " + (vault.refreshedAt(id)?.let {
                            DateFormat.getDateTimeInstance().format(Date(it))
                        } ?: "Not Available"),
                        color = Color.Gray, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isOther) {
                            TextButton(onClick = {
                                if (pair != null) onCheck(id, pair.first, pair.second)
                            }) {
                                Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp))
                                Text("Refresh")
                            }
                        }
                        TextButton(onClick = {
                            revealed = false
                            if (pair != null) clipboard.setText(AnnotatedString(pair.second))
                        }) {
                            Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(16.dp))
                            Text("Copy")
                        }
                        TextButton(onClick = { revealed = !revealed }) {
                            Icon(
                                if (revealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                null, modifier = Modifier.size(16.dp)
                            )
                            Text(if (revealed) "Hide" else "Show")
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { onDelete(id) }) {
                            Text("Delete", color = Color.Red)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryPlaceholder() {
    Column(Modifier.fillMaxSize().background(Pale).padding(18.dp)) {
        ChikiHeader(showBell = false)
        Text("History", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        Text("Coming soon — scans will appear here.", color = Color.Gray, modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun ProfilePlaceholder() {
    Column(Modifier.fillMaxSize().background(Pale).padding(18.dp)) {
        ChikiHeader(showBell = false)
        Text("Profile", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        Text("Local only. No account required.", color = Color.Gray, modifier = Modifier.padding(top = 12.dp))
        Text("Save dabane par hi key phone mein rahegi.", color = Color.Gray, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun GradButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(54.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(16.dp))
            .background(Grad)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

private fun mask(key: String): String =
    if (key.length < 9) "••••••••" else key.take(4) + "••••••••" + key.takeLast(4)

private fun detectProviderFromPrefix(raw: String): Provider? {
    val k = raw.trim()
    val id = listOf(
        "sk-ant-" to "anthropic",
        "sk-or-" to "openrouter",
        "sk-proj-" to "openai",
        "sk-svcacct-" to "openai",
        "gsk_" to "groq",
        "AIza" to "gemini",
        "xai-" to "xai",
        "hf_" to "huggingface"
    ).firstOrNull { k.startsWith(it.first) }?.second
    return Providers.all.firstOrNull { it.id == id }
}

private fun knownSite(raw: String): String {
    val k = raw.trim()
    return listOf(
        "ghp_" to "GitHub",
        "github_pat_" to "GitHub",
        "glpat-" to "GitLab",
        "sk_live_" to "Stripe",
        "sk_test_" to "Stripe",
        "r8_" to "Replicate",
        "pplx-" to "Perplexity"
    ).firstOrNull { k.startsWith(it.first) }?.second.orEmpty()
}
