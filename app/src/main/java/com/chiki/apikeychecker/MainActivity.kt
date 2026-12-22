package com.chiki.apikeychecker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Blue = Color(0xFF1F6FFF)
private val Mint = Color(0xFF5FE0A5)
private val Green = Color(0xFF137A55)
private val Ink = Color(0xFF07122E)
private val Soft = Color(0xFF5C6A85)
private val Pale = Color(0xFFF6F9FF)
private val Tint = Color(0xFFEAF2FF)
private val Grad = Brush.horizontalGradient(listOf(Blue, Mint))
private val Logo = R.drawable.chiki_robot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.light(0, 0))
        super.onCreate(savedInstanceState)
        val vault = SecureKeyStore(this)
        setContent { ChikiApp(vault) }
    }
}

@Composable
fun ChikiApp(vault: SecureKeyStore) {
    var page by remember { mutableStateOf("home") }
    var selected by remember { mutableStateOf<Provider?>(null) }
    var keyText by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<CheckResult?>(null) }
    var savedId by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    val goHome = { keyText = ""; selected = null; savedId = null; page = "home" }
    val onKey = { value: String ->
        keyText = value; savedId = null
        selected = detectProvider(value)
    }
    fun scan(target: Provider) {
        if (busy) return
        busy = true; result = null; selected = target
        val key = keyText.trim()
        scope.launch {
            result = withContext(Dispatchers.IO) { ApiChecker.check(target, key) }
            busy = false; page = "result"
        }
    }
    val onScan = {
        val target = selected
        if (target != null) scan(target) else page = "enter"
    }
    BackHandler(page != "home") { goHome() }

    MaterialTheme(colorScheme = lightColorScheme(primary = Blue, secondary = Mint, background = Pale, surface = Color.White)) {
        Scaffold(containerColor = Pale, bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(selected = page != "keys", onClick = goHome, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Home") })
                NavigationBarItem(selected = page == "keys", onClick = { page = "keys" }, icon = { Icon(Icons.Default.Key, null) }, label = { Text("My Keys") })
            }
        }) { padding ->
            val backdrop = Modifier.fillMaxSize().drawBehind {
                drawCircle(Color(0x553D8BFF), size.width * 0.45f, Offset(size.width, 0f))
                drawCircle(Color(0x335FE0A5), size.width * 0.35f, Offset(size.width * 1.05f, size.height * 0.22f))
            }
            Box(backdrop.padding(padding)) {
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(top = 14.dp, bottom = 24.dp)) {
                    item { Header(page != "home", goHome) }
                    val current = selected
                    when {
                        page == "keys" -> keys(vault, refresh, onAdd = { goHome(); page = "enter" },
                            onCheck = { id, target, key -> if (!busy) { keyText = key; savedId = id; vault.markRefreshed(id); scan(target) } },
                            onDelete = { vault.delete(it); refresh++ })
                        page == "enter" -> enter(keyText, onKey, current, { selected = it }, busy, onScan,
                            onSaveOther = { site -> vault.save(UUID.randomUUID().toString(), "other:$site", keyText.trim()); keyText = ""; refresh++; page = "keys" })
                        page == "result" && current != null -> results(current, result, keyText.trim()) {
                            val id = savedId ?: UUID.randomUUID().toString()
                            vault.save(id, current.id, keyText.trim()); savedId = id; refresh++; page = "keys"
                        }
                        else -> home(keyText, onKey, current, { selected = it }, busy, onScan)
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(back: Boolean, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (back) IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back", tint = Ink) }
        Image(painterResource(Logo), "Chiki", Modifier.size(58.dp).shadow(8.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(Color.White))
        Spacer(Modifier.width(12.dp))
        Column {
            Text("Chiki", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            Text("API Key Checker", color = Soft, fontSize = 13.sp, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().shadow(4.dp, RoundedCornerShape(22.dp)).background(Color.White, RoundedCornerShape(22.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun Headline(first: String, colored: String, last: String = "") {
    Text(buildAnnotatedString {
        append("$first\n")
        withStyle(SpanStyle(brush = Grad)) { append(colored) }
        if (last.isNotEmpty()) append("\n$last")
    }, fontSize = 40.sp, lineHeight = 45.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
}

@Composable
private fun KeyField(key: String, onKey: (String) -> Unit) {
    var show by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    OutlinedTextField(value = key, onValueChange = onKey, modifier = Modifier.fillMaxWidth(), singleLine = true,
        shape = RoundedCornerShape(16.dp), placeholder = { Text("Paste your API key here") },
        leadingIcon = { Icon(Icons.Default.Key, null, tint = Blue) },
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            Row {
                if (key.isEmpty()) IconButton(onClick = { clipboard.getText()?.let { onKey(it.text.trim()) } }) { Icon(Icons.Default.ContentPaste, "Paste") }
                else IconButton(onClick = { onKey("") }) { Icon(Icons.Default.Clear, "Clear") }
                IconButton(onClick = { show = !show }) { Icon(if (show) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Show") }
            }
        })
}

@Composable
private fun Chips(selected: Provider?, onPick: (Provider) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(Providers.all) { p ->
            val on = p.id == selected?.id
            Text(if (on) "✓ ${p.label}" else p.label, color = if (on) Blue else Ink, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (on) Tint else Color.White)
                    .border(1.dp, if (on) Blue else Color(0xFFDCE4F2), RoundedCornerShape(12.dp))
                    .clickable { onPick(p) }.padding(horizontal = 14.dp, vertical = 10.dp))
        }
    }
}

@Composable
private fun GradButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(60.dp).alpha(if (enabled) 1f else .5f).clip(RoundedCornerShape(20.dp)).background(Grad)
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Icon(Icons.Default.Shield, null, tint = Color.White)
        Spacer(Modifier.width(10.dp))
        Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        Icon(Icons.Default.ArrowForward, null, tint = Color.White)
    }
}

@Composable
private fun DetectLine(key: String, selected: Provider?) {
    if (key.isBlank()) return
    val site = knownSite(key)
    Text(when {
        selected != null -> "✓ Auto-detected: ${selected.label}"
        site.isNotEmpty() -> "$site ki key lagti hai (check support nahi)"
        else -> "Company pehchaan nahi hui, upar se chunein"
    }, color = if (selected != null) Green else Soft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Feature(icon: ImageVector, title: String, sub: String, modifier: Modifier) {
    Column(modifier.background(Color.White, RoundedCornerShape(16.dp)).padding(10.dp)) {
        Icon(icon, null, tint = Blue)
        Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Ink)
        Text(sub, color = Soft, fontSize = 11.sp)
    }
}

private fun LazyListScope.home(key: String, onKey: (String) -> Unit, selected: Provider?, onPick: (Provider) -> Unit, busy: Boolean, onScan: () -> Unit) {
    item {
        Text("Secure  •  Fast  •  Private", color = Blue, fontWeight = FontWeight.SemiBold, modifier = Modifier.background(Tint, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 6.dp))
        Spacer(Modifier.height(10.dp))
        Headline("Check your", "API keys", "in seconds.")
        Text("Validate your API keys before your next deploy.", color = Soft)
    }
    item {
        Panel {
            Text("Check an API Key", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
            KeyField(key, onKey)
            Chips(selected, onPick)
            DetectLine(key, selected)
            GradButton(if (busy) "Checking..." else "Check My Key", key.isNotBlank() && !busy, onScan)
            Text("Key tabhi save hoti hai jab aap Save dabate hain.", color = Soft, fontSize = 12.sp)
        }
    }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Feature(Icons.Default.Bolt, "Instant", "Live check", Modifier.weight(1f))
            Feature(Icons.Default.Lock, "Secure", "Encrypted", Modifier.weight(1f))
            Feature(Icons.Default.BarChart, "Usage", "Jahan mile", Modifier.weight(1f))
        }
    }
    item {
        Text("Supported Providers", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Ink)
        Spacer(Modifier.height(8.dp))
        Panel {
            Providers.all.chunked(3).forEach { row ->
                Row {
                    row.forEach { p -> Text(p.label, Modifier.weight(1f).clickable { onPick(p) }.padding(vertical = 6.dp), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Ink) }
                }
            }
        }
    }
}

private fun LazyListScope.enter(key: String, onKey: (String) -> Unit, selected: Provider?, onPick: (Provider) -> Unit, busy: Boolean, onScan: () -> Unit, onSaveOther: (String) -> Unit) {
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) { Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(if (it < 2) Blue else Tint)) }
        }
        Spacer(Modifier.height(16.dp))
        Headline("Enter your", "API Key")
        Text("Key paste karein aur scan dabayein.", color = Soft)
    }
    item {
        Panel {
            Text("Your API Key", fontWeight = FontWeight.Bold, color = Ink)
            KeyField(key, onKey)
            DetectLine(key, selected)
            Text("Company", color = Soft, fontSize = 13.sp)
            Chips(selected, onPick)
        }
    }
    item { GradButton(if (busy) "Checking..." else "Scan API Key", selected != null && key.isNotBlank() && !busy, onScan) }
    val site = knownSite(key)
    if (selected == null && site.isNotEmpty()) item { TextButton(onClick = { onSaveOther(site) }) { Text("$site key bina check kiye save karein") } }
    item { Text("Key sirf chuni hui company ko HTTPS se bheji jati hai.", color = Green, fontSize = 13.sp) }
}

@Composable
private fun Tile(title: String, value: String, modifier: Modifier) {
    Column(modifier.background(Color.White, RoundedCornerShape(18.dp)).padding(14.dp)) {
        Text(title, color = Soft, fontSize = 12.sp)
        Text(value, color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
    }
}

private fun LazyListScope.results(provider: Provider, result: CheckResult?, key: String, onSave: () -> Unit) {
    val valid = result?.valid == true
    val meta = result?.metadata.orEmpty()
    item { Text("Scan Result", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = Ink) }
    item {
        Row(Modifier.fillMaxWidth().background(if (valid) Color(0xFFE3F8EE) else Color(0xFFFFF0E6), RoundedCornerShape(20.dp)).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (valid) Icons.Default.CheckCircle else Icons.Default.Info, null, tint = if (valid) Green else Color(0xFFB45309), modifier = Modifier.size(42.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(if (valid) "API Key is Valid" else result?.status ?: "Not Available", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(result?.detail.orEmpty(), color = Soft, fontSize = 13.sp)
            }
        }
    }
    item {
        Panel {
            Text(provider.label, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            if (provider.baseUrl.isNotBlank()) Text(provider.baseUrl.substringAfter("://").substringBefore("/"), color = Soft)
            val clipboard = LocalClipboardManager.current
            Row(Modifier.fillMaxWidth().background(Tint, RoundedCornerShape(14.dp)).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(mask(key), Modifier.weight(1f), color = Ink)
                IconButton(onClick = { clipboard.setText(AnnotatedString(key)) }) { Icon(Icons.Default.ContentCopy, "Copy", tint = Blue) }
            }
        }
    }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("Limit", meta["Total limit"] ?: "N/A", Modifier.weight(1f))
            Tile("Used", meta["Used"] ?: "N/A", Modifier.weight(1f))
            Tile("Remaining", meta["Remaining"] ?: meta["Balance"] ?: "N/A", Modifier.weight(1f))
        }
    }
    val limit = meta["Total limit"]?.toFloatOrNull()
    val left = meta["Remaining"]?.toFloatOrNull()
    if (limit != null && left != null && limit > 0f) item {
        Panel {
            val fraction = (left / limit).coerceIn(0f, 1f)
            Text("${(fraction * 100).toInt()}% limit bachi hai", fontWeight = FontWeight.Bold, color = Ink)
            Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Tint)) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(Grad))
            }
        }
    }
    val extra = meta.filterKeys { it !in listOf("Total limit", "Used", "Remaining") }
    item {
        Panel {
            Text("Details", fontWeight = FontWeight.Bold, color = Ink)
            if (extra.isEmpty()) Text("Is company ne aur koi jaankari nahi di.", color = Soft, fontSize = 13.sp)
            extra.forEach { (label, value) -> Text("$label: $value", color = Ink, fontSize = 14.sp) }
        }
    }
    if (valid) item { GradButton("Save Key", true, onSave) }
    item { Text("Available Models (${result?.models?.size ?: 0})", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Ink) }
    items(result?.models.orEmpty()) { Text(it, Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(12.dp)).padding(14.dp), color = Ink) }
}

private fun LazyListScope.keys(vault: SecureKeyStore, refresh: Int, onAdd: () -> Unit, onCheck: (String, Provider, String) -> Unit, onDelete: (String) -> Unit) {
    val ids = vault.ids().toList()
    item(key = "title$refresh") {
        Text("Saved API Keys", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        Text("${ids.size} keys • is phone par encrypted", color = Soft)
        Spacer(Modifier.height(10.dp))
        GradButton("Add Key", true, onAdd)
    }
    if (ids.isEmpty()) item { Text("Abhi koi key save nahi hai.", color = Soft) }
    items(ids, key = { it }) { id ->
        val pair = vault.read(id)
        val secret = pair?.second.orEmpty()
        val provider = Providers.all.firstOrNull { it.id == pair?.first }
        var revealed by remember { mutableStateOf(false) }
        val clipboard = LocalClipboardManager.current
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(provider?.label ?: pair?.first?.removePrefix("other:") ?: "Provider", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink)
                    Text(if (revealed) secret else mask(secret), color = Soft)
                }
                if (provider != null) IconButton(onClick = { onCheck(id, provider, secret) }) { Icon(Icons.Default.Refresh, "Refresh", tint = Blue) }
            }
            Text("Last refreshed: " + (vault.refreshedAt(id)?.let { DateFormat.getDateTimeInstance().format(Date(it)) } ?: "N/A"), color = Soft, fontSize = 11.sp)
            Row {
                IconButton(onClick = { revealed = !revealed }) { Icon(if (revealed) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Show") }
                IconButton(onClick = { clipboard.setText(AnnotatedString(secret)) }) { Icon(Icons.Default.ContentCopy, "Copy") }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { onDelete(id) }) { Icon(Icons.Default.Delete, "Delete", tint = Color.Red) }
            }
        }
    }
}

private fun mask(key: String): String = if (key.length < 9) "••••••••" else key.take(4) + "••••••••" + key.takeLast(4)

// Sirf shuruaati akshar phone mein dekhe jate hain; key kisi company ko try karne ke liye nahi bheji jati.
private fun detectProvider(raw: String): Provider? {
    val k = raw.trim()
    val id = listOf("sk-ant-" to "anthropic", "sk-or-" to "openrouter", "sk-proj-" to "openai", "sk-svcacct-" to "openai", "sk-admin-" to "openai",
        "gsk_" to "groq", "AIza" to "gemini", "xai-" to "xai", "hf_" to "huggingface").firstOrNull { k.startsWith(it.first) }?.second
    return Providers.all.firstOrNull { it.id == id }
}

private fun knownSite(raw: String): String {
    val k = raw.trim()
    return listOf("ghp_" to "GitHub", "github_pat_" to "GitHub", "glpat-" to "GitLab", "sk_live_" to "Stripe", "sk_test_" to "Stripe",
        "r8_" to "Replicate", "pplx-" to "Perplexity", "nvapi-" to "NVIDIA", "tvly-" to "Tavily").firstOrNull { k.startsWith(it.first) }?.second.orEmpty()
}
