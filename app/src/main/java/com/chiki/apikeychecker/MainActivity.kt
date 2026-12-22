package com.chiki.apikeychecker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.AnnotatedString
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private val Blue = Color(0xFF2678F5)
private val Mint = Color(0xFF63DFAE)
private val Green = Color(0xFF137A55)
private val Ink = Color(0xFF111A32)
private val Pale = Color(0xFFF5F9FF)
private val Grad = Brush.horizontalGradient(listOf(Blue, Mint))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Halke background par status bar ke icons kaale dikhen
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
    var siteName by remember { mutableStateOf("") }
    var keyText by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<CheckResult?>(null) }
    var savedId by remember { mutableStateOf<String?>(null) }
    var showKey by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }

    val goHome = { keyText=""; siteName=""; selected=null; savedId=null; showKey=false; page="home" }
    val startAdd = { keyText=""; siteName=""; selected=null; savedId=null; showKey=false; page="enter" }
    val onKey = { value:String ->
        keyText=value; savedId=null
        selected=detectProviderFromPrefix(value)
        siteName=knownSite(value)
    }
    fun scan(target:Provider, key:String) {
        if (busy) return
        busy=true; result=null; selected=target
        scope.launch {
            result=withContext(Dispatchers.IO){ApiChecker.check(target,key.trim())}
            busy=false; page="result"
        }
    }
    androidx.activity.compose.BackHandler(page!="home") { goHome() }

    MaterialTheme(colorScheme = lightColorScheme(primary = Blue, secondary = Mint, background = Pale, surface = Color.White)) {
        Scaffold(containerColor = Pale, bottomBar = {
            NavigationBar(containerColor = Color.White) {
                listOf("Home","My Keys").forEachIndexed { i, label ->
                    NavigationBarItem(selected = (i==1)==(page=="keys"), onClick = { if(i==1) page="keys" else goHome() },
                        icon = { Icon(if(i==0) Icons.Default.Home else Icons.Default.Key, null) }, label = { Text(label) })
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal=18.dp)) {
                Row(Modifier.fillMaxWidth().padding(top=18.dp,bottom=14.dp), verticalAlignment=Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.chiki_robot), "Chiki", Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)))
                    Spacer(Modifier.width(10.dp))
                    Column { Text("Chiki", fontSize=29.sp, fontWeight=FontWeight.ExtraBold, color=Ink); Text("API Key Checker", color=Color.Gray, fontSize=13.sp) }
                }
                val current = selected
                when {
                    page == "enter" -> EnterScreen(current, { selected=it }, keyText, onKey, siteName, { siteName=it }, showKey, {showKey=it}, busy,
                        onCheck = { if(current!=null) scan(current,keyText) },
                        onSaveOther = { vault.save(UUID.randomUUID().toString(),"other:"+siteName.trim(),keyText.trim()); keyText=""; refresh++; page="keys" },
                        onBack=goHome)
                    page == "result" && current != null -> ResultScreen(current,result, onSave={
                        val id=savedId ?: UUID.randomUUID().toString()
                        vault.save(id,current.id,keyText.trim()); savedId=id; refresh++; page="keys"
                    }, onBack=goHome)
                    page == "keys" -> KeysScreen(vault,refresh,{ id,p,k ->
                        val target=Providers.all.firstOrNull{it.id==p}
                        if(target!=null && !busy) { keyText=k; savedId=id; vault.markRefreshed(id); scan(target,k) }
                    },{id->vault.delete(id);refresh++})
                    else -> HomeScreen(keyText, onKey, current, showKey, {showKey=it}, busy,
                        onScan = {
                            // Company pehchani gayi to seedha scan, warna user se poochho
                            if(current!=null) scan(current,keyText) else page="enter"
                        },
                        onProvider={startAdd();selected=it})
                }
            }
        }
    }
}

@Composable
private fun KeyField(key:String,onKey:(String)->Unit,show:Boolean,onShow:(Boolean)->Unit) {
    OutlinedTextField(value=key,onValueChange=onKey,label={Text("Your API Key")},placeholder={Text("Paste key here")},
        modifier=Modifier.fillMaxWidth(),singleLine=true,
        visualTransformation=if(show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),
        trailingIcon={IconButton(onClick={onShow(!show)}){Icon(if(show) Icons.Default.VisibilityOff else Icons.Default.Visibility,null)}})
}

@Composable
private fun HomeScreen(key:String,onKey:(String)->Unit,detected:Provider?,show:Boolean,onShow:(Boolean)->Unit,busy:Boolean,onScan:()->Unit,onProvider:(Provider)->Unit) {
    LazyColumn(verticalArrangement=Arrangement.spacedBy(16.dp), contentPadding=PaddingValues(bottom=24.dp)) {
        item {
            Text("Secure  •  Fast  •  Private", color=Blue, fontWeight=FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Text(buildAnnotatedString { append("Check your\n"); withStyle(SpanStyle(brush=Grad)) { append("API keys") }; append("\nin seconds.") }, fontSize=38.sp, lineHeight=42.sp, fontWeight=FontWeight.ExtraBold, color=Ink)
        }
        item {
            Card(shape=RoundedCornerShape(24.dp), colors=CardDefaults.cardColors(containerColor=Color.White)) {
                Column(Modifier.padding(18.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text("Check an API Key", fontSize=20.sp, fontWeight=FontWeight.Bold)
                    KeyField(key,onKey,show,onShow)
                    if(key.isNotBlank()) Text(
                        if(detected!=null) "✓ "+detected.label+" pehchana gaya" else "Company pehchaan nahi hui, agle page par chunein",
                        color=if(detected!=null) Green else Color.Gray, fontSize=13.sp)
                    GradButton(if(busy) "Checking..." else "Check My Key  →", key.isNotBlank() && !busy, onScan)
                    Text("Key phone mein tabhi save hogi jab aap Save dabayenge.", color=Color.Gray, fontSize=12.sp)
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
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EnterScreen(provider:Provider?,onProvider:(Provider)->Unit,key:String,onKey:(String)->Unit,name:String,onName:(String)->Unit,show:Boolean,onShow:(Boolean)->Unit,busy:Boolean,onCheck:()->Unit,onSaveOther:()->Unit,onBack:()->Unit) {
    LazyColumn(verticalArrangement=Arrangement.spacedBy(14.dp),contentPadding=PaddingValues(bottom=24.dp)) {
        item {
            Text("‹  Back",Modifier.clickable{onBack()},color=Blue)
            Text("Enter your\nAPI Key",fontSize=34.sp,lineHeight=40.sp,fontWeight=FontWeight.ExtraBold,color=Ink)
            Text("Sahi company chunein. Chiki key sirf usi company ko bhejta hai.",color=Color.Gray)
        }
        item {
            Text("Provider",fontWeight=FontWeight.Bold)
            var expanded by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={expanded=it}) {
                OutlinedTextField(value=provider?.label ?: "Provider chunein",onValueChange={},readOnly=true,modifier=Modifier.fillMaxWidth().menuAnchor(),trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)})
                ExposedDropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) { Providers.all.forEach { p -> DropdownMenuItem(text={Text(p.label)},onClick={onProvider(p);expanded=false}) } }
            }
        }
        item { KeyField(key,onKey,show,onShow) }
        item {
            if(provider!=null) Text("✓ "+provider.label, color=Blue, fontWeight=FontWeight.Bold)
            else if(key.isNotBlank()) {
                Text("Upar se company chuniye, ya website ka naam likh kar bina check kiye save kijiye.", color=Color.Gray, fontSize=13.sp)
                OutlinedTextField(name,onName,label={Text("Website ka naam")},singleLine=true,modifier=Modifier.fillMaxWidth())
            }
        }
        item {
            if(provider==null && name.isNotBlank()) GradButton("Save: "+name, key.isNotBlank(), onSaveOther)
            else GradButton(if(busy) "Checking..." else "Scan API Key  →", provider!=null && key.isNotBlank() && !busy, onCheck)
        }
        item { Text("Safety: one selected provider • HTTPS • GET only • no chat/image/audio/POST calls.",color=Green,fontSize=13.sp) }
    }
}

@Composable
private fun ResultScreen(provider:Provider,result:CheckResult?,onSave:()->Unit,onBack:()->Unit) {
    LazyColumn(verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(bottom=24.dp)) {
        item { Text("‹  Back",Modifier.clickable{onBack()},color=Blue); Text("Scan Result",fontSize=30.sp,fontWeight=FontWeight.Bold,color=Ink) }
        item {
            Card(colors=CardDefaults.cardColors(containerColor=Color.White)) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text(if(result?.valid==true) "✓  API Key is Valid" else "ⓘ  ${result?.status ?: "Not Available"}",fontSize=21.sp,fontWeight=FontWeight.Bold,color=if(result?.valid==true) Green else Ink)
                    Text(provider.label+" • "+(result?.detail ?: "Not Available"),color=Color.Gray)
                }
            }
        }
        item {
            Card(colors=CardDefaults.cardColors(containerColor=Color.White)) {
                Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("Limit aur Credit",fontWeight=FontWeight.Bold,fontSize=19.sp,color=Ink)
                    val known = result?.metadata.orEmpty()
                    listOf("Balance","Total limit","Used","Remaining").forEach { label -> Text("$label: " + (known[label] ?: "Not Available"), color=Ink) }
                    known.filterKeys { it !in listOf("Balance","Total limit","Used","Remaining") }.forEach { (label,value) -> Text("$label: $value",color=Ink) }
                    if(known.isEmpty()) Text("Is check se koi limit ya balance ki jaankari nahi mili.",color=Color.Gray,fontSize=12.sp)
                }
            }
        }
        if(result?.valid==true) item { GradButton("Save Encrypted on Device", true, onSave) }
        item { Text("Available Models (${result?.models?.size ?: 0})",fontWeight=FontWeight.Bold,fontSize=19.sp) }
        items(result?.models.orEmpty()) { Text("•  $it",modifier=Modifier.fillMaxWidth().background(Color.White,RoundedCornerShape(10.dp)).padding(12.dp),color=Ink) }
    }
}

@Composable
private fun KeysScreen(vault:SecureKeyStore,refresh:Int,onCheck:(String,String,String)->Unit,onDelete:(String)->Unit) {
    val ids=remember(refresh) { vault.ids().toList() }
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
                    Text(Providers.all.firstOrNull{it.id==pair?.first}?.label ?: pair?.first?.removePrefix("other:") ?: "Provider",fontWeight=FontWeight.Bold)
                    Text(if(revealed) pair?.second.orEmpty() else mask(pair?.second.orEmpty()),color=Color.Gray)
                    Text("Last refreshed: " + (vault.refreshedAt(id)?.let { DateFormat.getDateTimeInstance().format(Date(it)) } ?: "Not Available"),
                        color=Color.Gray,fontSize=11.sp)
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        if(Providers.all.any{it.id==pair?.first}) TextButton(onClick={if(pair!=null)onCheck(id,pair.first,pair.second)}){Icon(Icons.Default.Refresh,null);Text("Refresh")}
                        TextButton(onClick={revealed=false; if(pair!=null) clipboard.setText(AnnotatedString(pair.second))}){Icon(Icons.Default.ContentCopy,null);Text("Copy")}
                        TextButton(onClick={revealed=!revealed}){Text(if(revealed) "Hide" else "Show")}
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick={onDelete(id)}){Text("Delete",color=Color.Red)}
                    }
                }
            }
        }
    }
}

private fun mask(key:String):String = if(key.length<9) "••••••••" else key.take(4)+"••••••••"+key.takeLast(4)

@Composable
private fun GradButton(text:String, enabled:Boolean, onClick:()->Unit) {
    Box(Modifier.fillMaxWidth().height(56.dp).alpha(if(enabled) 1f else .4f).clip(RoundedCornerShape(18.dp)).background(Grad).clickable(enabled=enabled,onClick=onClick), contentAlignment=Alignment.Center) {
        Text(text, color=Color.White, fontSize=17.sp, fontWeight=FontWeight.Bold)
    }
}

private fun detectProviderFromPrefix(raw:String): Provider? {
    val k=raw.trim()
    val id=listOf("sk-ant-" to "anthropic","sk-or-" to "openrouter","sk-proj-" to "openai","sk-svcacct-" to "openai",
        "gsk_" to "groq","AIza" to "gemini","xai-" to "xai","hf_" to "huggingface").firstOrNull{k.startsWith(it.first)}?.second
    return Providers.all.firstOrNull{it.id==id}
}

private fun knownSite(raw:String): String {
    val k=raw.trim()
    return listOf("ghp_" to "GitHub","github_pat_" to "GitHub","glpat-" to "GitLab","sk_live_" to "Stripe","sk_test_" to "Stripe",
        "r8_" to "Replicate","pplx-" to "Perplexity").firstOrNull{k.startsWith(it.first)}?.second.orEmpty()
}
