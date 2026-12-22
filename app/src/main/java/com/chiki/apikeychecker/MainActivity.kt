package com.chiki.apikeychecker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private val Blue = Color(0xFF2678F5)
private val Mint = Color(0xFF63DFAE)
private val Ink = Color(0xFF111A32)
private val Pale = Color(0xFFF5F9FF)
private val Grad = Brush.linearGradient(listOf(Blue, Mint))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val vault = SecureKeyStore(this)
        setContent { ChikiApp(vault) }
    }
}

@Composable
fun ChikiApp(vault: SecureKeyStore) {
    var page by remember { mutableStateOf("home") }
    var selected by remember { mutableStateOf<Provider?>(null) }
    var siteName by remember { mutableStateOf("") }
    var keyText by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<CheckResult?>(null) }
    var savedId by remember { mutableStateOf<String?>(null) }
    var showKey by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    val startAdd = { keyText=""; siteName=""; selected=null; savedId=null; showKey=false; page="enter" }
    androidx.activity.compose.BackHandler(page!="home") { page="home" }

    MaterialTheme(colorScheme = lightColorScheme(primary = Blue, secondary = Mint, background = Pale, surface = Color.White)) {
        Scaffold(containerColor = Pale, bottomBar = {
            NavigationBar(containerColor = Color.White) {
                listOf("Home","My Keys").forEachIndexed { i, label ->
                    NavigationBarItem(selected = (i==1)==(page=="keys"), onClick = { page = if(i==1) "keys" else "home" },
                        icon = { Icon(if(i==0) Icons.Default.Home else Icons.Default.Key, null) }, label = { Text(label) })
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal=18.dp)) {
                Row(Modifier.fillMaxWidth().padding(top=18.dp,bottom=14.dp), verticalAlignment=Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.chiki_robot), "Chiki", Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)))
                    Spacer(Modifier.width(10.dp))
                    Column { Text("Chiki", fontSize=29.sp, fontWeight=FontWeight.ExtraBold, color=Ink); Text("API Key Checker", color=Color.Gray, fontSize=13.sp) }
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Default.NotificationsNone, null, tint=Ink)
                }
                when {
                    page == "enter" -> EnterScreen(
                        selected, { selected = it }, siteName, { siteName = it }, keyText, { keyText = it }, showKey, { showKey = it }, busy,
                        onCheck = {
                            val p = selected
                            if(p!=null) { busy=true; result=null
                                scope.launch { result=withContext(Dispatchers.IO){ApiChecker.check(p,keyText.trim())}; busy=false; page="result" } }
                        },
                        onSaveOther = { vault.save(UUID.randomUUID().toString(),"other:"+siteName.trim(),keyText.trim()); keyText=""; refresh++; page="keys" },
                        onBack={page="home"})
                    page == "result" -> ResultScreen(selected!!,result, onSave={
                        val id=savedId ?: UUID.randomUUID().toString()
                        vault.save(id,selected!!.id,keyText.trim()); savedId=id; refresh++; page="keys"
                    }, onBack={page="home"})
                    page == "keys" -> KeysScreen(vault,refresh,{refresh++},{ id,p,k ->
                        // Saved key sirf apni company ko jaati hai; "other" keys kahin nahi jaati.
                        val target=Providers.all.firstOrNull{it.id==p}
                        if(target!=null && !busy) { selected=target; keyText=k; savedId=id; busy=true
                            scope.launch { result=withContext(Dispatchers.IO){ApiChecker.check(target,k)}; vault.markRefreshed(id); busy=false; page="result" } }
                    },{id->vault.delete(id);refresh++})
                    else -> HomeScreen(onAdd={startAdd()}, onProvider={startAdd();selected=it})
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(onAdd:()->Unit,onProvider:(Provider)->Unit) {
    LazyColumn(verticalArrangement=Arrangement.spacedBy(16.dp), contentPadding=PaddingValues(bottom=24.dp)) {
        item {
            Text("Secure  •  Fast  •  Private", color=Blue, fontWeight=FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Text(buildAnnotatedString { append("Check your\n"); withStyle(SpanStyle(brush=Grad)) { append("API keys") }; append("\nin seconds.") }, fontSize=38.sp, lineHeight=42.sp, fontWeight=FontWeight.ExtraBold, color=Ink)
            Text("Validate API access using safe, read-only checks.", color=Color.Gray, fontSize=15.sp)
        }
        item {
            Card(shape=RoundedCornerShape(24.dp), colors=CardDefaults.cardColors(containerColor=Color.White)) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) { Text("Check an API Key", fontSize=20.sp, fontWeight=FontWeight.Bold); Spacer(Modifier.weight(1f)); Text("GET only", color=Mint, fontWeight=FontWeight.Bold) }
                    Spacer(Modifier.height(18.dp))
                    Button(onClick=onAdd, modifier=Modifier.fillMaxWidth().height(56.dp), shape=RoundedCornerShape(15.dp), colors=ButtonDefaults.buttonColors(containerColor=Blue)) {
                        Icon(Icons.Default.Shield, null); Spacer(Modifier.width(8.dp)); Text("Check My Key", fontSize=17.sp)
                    }
                    Text("Your key is encrypted on this device and never sent to Chiki servers.", color=Color.Gray, fontSize=12.sp, modifier=Modifier.padding(top=12.dp))
                }
            }
        }
        item { Text("Supported Providers", fontWeight=FontWeight.Bold, fontSize=20.sp, color=Ink) }
        items(Providers.all) { p ->
            Card(Modifier.fillMaxWidth().clickable { onProvider(p) }, colors=CardDefaults.cardColors(containerColor=Color.White)) {
                Row(Modifier.padding(16.dp), verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).background(Pale,RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){Text(p.label.take(1),fontWeight=FontWeight.Bold,color=Blue,fontSize=22.sp)}
                    Text(p.label,Modifier.padding(start=12.dp),fontWeight=FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f)); Icon(Icons.Default.ChevronRight,null,tint=Blue)
                }
            }
        }
        item { Text("Usage, billing balance, plan and expiry are shown only when the provider exposes them through a safe documented GET endpoint. Otherwise: Not Available.", color=Color.Gray, fontSize=12.sp) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EnterScreen(
    provider: Provider?, onProvider: (Provider) -> Unit,
    siteName: String, onSiteName: (String) -> Unit,
    key: String, onKey: (String) -> Unit,
    show: Boolean, onShow: (Boolean) -> Unit,
    busy: Boolean, onCheck: () -> Unit, onSaveOther: () -> Unit, onBack: () -> Unit
) {
    LazyColumn(verticalArrangement=Arrangement.spacedBy(14.dp),contentPadding=PaddingValues(bottom=24.dp)) {
        item { Text("‹  Back",Modifier.clickable{onBack()},color=Blue); Text("Enter your\nAPI Key",fontSize=34.sp,fontWeight=FontWeight.ExtraBold,color=Ink); Text("Choose the exact provider first. Chiki will never test the key against other companies.",color=Color.Gray) }
        item {
            Text("Provider",fontWeight=FontWeight.Bold)
            var expanded by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={expanded=it}) {
                OutlinedTextField(value=provider?.label ?: "Select provider",onValueChange={},readOnly=true,modifier=Modifier.fillMaxWidth().menuAnchor(),trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)})
                ExposedDropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) { Providers.all.forEach { p -> DropdownMenuItem(text={Text(p.label)},onClick={onProvider(p);expanded=false}) } }
            }
        }
        item {
            OutlinedTextField(value=key,onValueChange=onKey,label={Text("Your API Key")},placeholder={Text("Paste key here")},modifier=Modifier.fillMaxWidth(),singleLine=true,visualTransformation=if(show) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),trailingIcon={IconButton(onClick={onShow(!show)}){Icon(if(show) Icons.Default.VisibilityOff else Icons.Default.Visibility,null)}})
        }
        item {
            OutlinedButton(
                onClick = { detectProviderFromPrefix(key)?.let(onProvider) },
                enabled = key.isNotBlank() && detectProviderFromPrefix(key) != null,
                modifier = Modifier.fillMaxWidth()
            ) { Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(8.dp)); Text("Auto-detect provider") }
            if (key.isNotBlank() && detectProviderFromPrefix(key) == null) {
                Text("Provider prefix is ambiguous or unknown. Select the provider manually; Chiki will not test other providers.", color = Color.Gray, fontSize = 12.sp)
            }
        }
        item {
            if (provider == null) {
                OutlinedTextField(value=siteName, onValueChange=onSiteName, label={Text("Site / service name (optional)")}, modifier=Modifier.fillMaxWidth(), singleLine=true)
                Text("Unknown provider: key will be saved locally only. No network request will be made.", color=Color.Gray, fontSize=12.sp)
            }
        }
        item {
            if (provider != null) {
                Button(onClick=onCheck,enabled=key.isNotBlank()&&!busy,modifier=Modifier.fillMaxWidth().height(56.dp),colors=ButtonDefaults.buttonColors(containerColor=Blue)) { if(busy) CircularProgressIndicator(color=Color.White,modifier=Modifier.size(20.dp)) else Text("Scan API Key  →",fontSize=17.sp) }
            } else {
                Button(onClick=onSaveOther,enabled=key.isNotBlank()&&siteName.isNotBlank(),modifier=Modifier.fillMaxWidth().height(56.dp),colors=ButtonDefaults.buttonColors(containerColor=Blue)) { Text("Save locally only") }
            }
        }
        item { Text("Safety: one selected provider • HTTPS • GET only • no chat/image/audio/POST calls.",color=Mint,fontSize=13.sp) }
    }
}

@Composable
private fun ResultScreen(provider:Provider,result:CheckResult?,onSave:()->Unit,onBack:()->Unit) {
    LazyColumn(verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(bottom=24.dp)) {
        item { Text("‹  Back",Modifier.clickable{onBack()},color=Blue); Text("Scan Result",fontSize=30.sp,fontWeight=FontWeight.Bold,color=Ink) }
        item {
            Card(colors=CardDefaults.cardColors(containerColor=Color.White)) {
                Column(Modifier.padding(18.dp)) {
                    Text(if(result?.valid==true) "✓  API Key is Valid" else "ⓘ  ${result?.status ?: "Not Available"}",fontSize=21.sp,fontWeight=FontWeight.Bold,color=if(result?.valid==true) Mint else Ink)
                    Text(provider.label+" • "+(result?.detail ?: "Not Available"),color=Color.Gray)
                }
            }
        }
        item { Text("Available Models",fontWeight=FontWeight.Bold,fontSize=19.sp) }
        if(result?.models?.isNotEmpty()==true) items(result.models) { Text("•  $it",modifier=Modifier.fillMaxWidth().background(Color.White,RoundedCornerShape(10.dp)).padding(12.dp),color=Ink) }
        else item { Text("Not Available",color=Color.Gray) }
        item {
            Card(colors=CardDefaults.cardColors(containerColor=Color.White)) {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    val known = result?.metadata.orEmpty()
                    val fields = listOf("Plan","Balance","Total limit","Used","Remaining","Daily usage","Weekly usage","Monthly usage","Rate limit","Created date","Expiry date","Chat / Image / Audio / Embedding capabilities")
                    fields.forEach { label -> Text("$label: " + (known[label] ?: "Not Available"), color=Ink) }
                    known.filterKeys { it !in fields }.forEach { (label,value) -> Text("$label: $value",color=Ink) }
                }
            }
        }
        item { Button(onClick=onSave,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Blue)){Text("Save Encrypted on Device")} }
    }
}

@Composable
private fun KeysScreen(vault:SecureKeyStore,refresh:Int,onRefresh:()->Unit,onCheck:(String,String,String)->Unit,onDelete:(String)->Unit) {
    val ids=vault.ids().toList()
    val clipboard=LocalClipboardManager.current
    LazyColumn(verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(bottom=24.dp)) {
        item {
            Text("Saved API Keys",fontSize=27.sp,fontWeight=FontWeight.ExtraBold,color=Ink)
            Text("${ids.size} keys • encrypted on this device",color=Color.Gray)
        }
        if(ids.isEmpty()) item { Text("No saved keys yet.",color=Color.Gray) }
        items(ids) { id ->
            val pair=vault.read(id)
            var revealed by remember(id) { mutableStateOf(false) }
            Card(colors=CardDefaults.cardColors(containerColor=Color.White)) {
                Column(Modifier.padding(14.dp)) {
                    val label = if (pair?.first?.startsWith("other:")==true) pair.first.removePrefix("other:") else (Providers.all.firstOrNull{it.id==pair?.first}?.label ?: "Provider")
                    Text(label,fontWeight=FontWeight.Bold)
                    Text(if(revealed) pair?.second.orEmpty() else mask(pair?.second.orEmpty()),color=Color.Gray)
                    Text("Last refreshed: " + (vault.refreshedAt(id)?.let { DateFormat.getDateTimeInstance().format(Date(it)) } ?: "Not Available"),
                        color=Color.Gray,fontSize=11.sp)
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        if (pair?.first?.startsWith("other:") != true) {
                            TextButton(onClick={if(pair!=null)onCheck(id,pair.first,pair.second)}){Icon(Icons.Default.Refresh,null);Text("Refresh")}
                        }
                        TextButton(onClick={revealed=false; if(pair!=null) clipboard.setText(AnnotatedString(pair.second))}){Icon(Icons.Default.ContentCopy,null);Text("Copy")}
                        TextButton(onClick={revealed=!revealed}){Icon(if(revealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,null);Text(if(revealed) "Hide" else "Show")}
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick={onDelete(id)}){Text("Delete",color=Color.Red)}
                    }
                }
            }
        }
    }
}
private fun mask(key:String):String = if(key.length<9) "••••••••" else key.take(4)+"••••••••"+key.takeLast(4)

/**
 * Detect only prefixes that are distinctive enough to identify one provider.
 * Generic "sk-" prefixes are deliberately excluded because multiple providers use them.
 */
private fun detectProviderFromPrefix(raw: String): Provider? {
    val key = raw.trim()
    val id = when {
        key.startsWith("sk-ant-") -> "anthropic"
        key.startsWith("sk-or-") -> "openrouter"
        key.startsWith("gsk_") -> "groq"
        key.startsWith("AIza") -> "gemini"
        key.startsWith("xai-") -> "xai"
        key.startsWith("hf_") -> "huggingface"
        key.startsWith("sk-proj-") -> "openai"
        else -> return null
    }
    return Providers.all.firstOrNull { it.id == id }
}

// Extra helper kept for possible future UI of "other" keys
private fun guessOtherSite(key: String): String {
    val k = key.trim()
    return listOf("sk-" to "OpenAI-style", "r8_" to "Replicate","pplx-" to "Perplexity").firstOrNull{k.startsWith(it.first)}?.second.orEmpty()
}
