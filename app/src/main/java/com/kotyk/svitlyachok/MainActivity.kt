package com.kotyk.svitlyachok

import android.Manifest
import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.time.Instant


class MainActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        window.statusBarColor=android.graphics.Color.rgb(14,14,20)
        window.navigationBarColor=window.statusBarColor
        setContent {
            val opt by remember { options() }.collectAsState(initial=null)
            LaunchedEffect(Unit){initLanguage()}
            opt?.let { Screen(it) } ?: Surface(color=colorThemes.first().card,modifier=Modifier.fillMaxSize()) {}
        }
    }
}
@Composable private fun Screen(opt:Options){
    val c=LocalContext.current
    var now by remember {mutableStateOf(Instant.now())}
    LaunchedEffect(Unit){while(true){now=Instant.now();delay(5000)}}
    val theme=colorThemeAt(now,opt.scene,opt.theme)
    val activity=c as? android.app.Activity
    SideEffect {
        activity?.window?.let { window ->
            window.statusBarColor=theme.card.toArgb()
            window.navigationBarColor=theme.card.toArgb()
            window.decorView.systemUiVisibility=if(theme.isDark) 0 else
                android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
    }
    val l=remember(opt.lang){Strings(opt.lang)}
    var snap by remember(opt.region){mutableStateOf(Snapshot())}
    var busy by remember(opt.region){mutableStateOf(false)}
    var reload by remember{mutableIntStateOf(0)}
    val rev by Repository.changes.collectAsState()
    LaunchedEffect(opt.region,rev){
        val saved=Repository.load(c,opt.region)
        if(!busy && (saved.saved!=snap.saved || saved.issue!=snap.issue || snap.issue=="Loading"))snap=saved
    }
    LaunchedEffect(opt.region,reload,opt.alerts,opt.lead,opt.group){
        snap=Repository.load(c,opt.region)
        while(true){
            busy=true
            try{
                snap=Repository.refresh(c,opt.region)
                val latest=c.options().first()
                if(latest.region==opt.region)reconcile(c,latest,snap)
                refreshWidgets(c)
            }finally{busy=false}
            delay(if(snap.issue.isEmpty())300000 else 60000)
        }
    }
    LaunchedEffect(opt.lang,opt.pet,opt.scene,opt.theme){c.channel(l);refreshWidgets(c)}
    var page by rememberSaveable{mutableStateOf("Home")}
    var battery by rememberSaveable{mutableStateOf(false)}
    BackHandler(page!="Home"){if(battery)battery=false else page="Home"}
    var day by rememberSaveable{mutableIntStateOf(0)}
    var expanded by remember(opt.region){mutableStateOf(false)}
    val group=snap.schedule.choose(opt.group)
    val kyivNow=now.atZone(kyiv)
    val date=kyivNow.toLocalDate().plusDays(day.toLong())
    val cells=snap.schedule.slots(date,group)
    val event=current(snap.schedule,group,now,l,snap.issue)
    val cat=catAt(snap.schedule,group,now,event)
    val animate=opt.motion && ValueAnimator.areAnimatorsEnabled()
    val scheme=if(theme.isDark) darkColorScheme(primary=theme.accent,onPrimary=theme.card,primaryContainer=theme.accentSoft,onPrimaryContainer=theme.ink,
        background=theme.card,surface=theme.card,onBackground=theme.ink,onSurface=theme.ink,onSurfaceVariant=theme.muted,surfaceVariant=theme.accentSoft,
        secondary=theme.accent,onSecondary=theme.card,secondaryContainer=theme.accentSoft,onSecondaryContainer=theme.ink)
    else lightColorScheme(primary=theme.accent,onPrimary=theme.card,primaryContainer=theme.accentSoft,onPrimaryContainer=theme.ink,
        background=theme.card,surface=theme.card,onBackground=theme.ink,onSurface=theme.ink,onSurfaceVariant=theme.muted,surfaceVariant=theme.accentSoft,
        secondary=theme.accent,onSecondary=theme.card,secondaryContainer=theme.accentSoft,onSecondaryContainer=theme.ink)
    CompositionLocalProvider(LocalColorTheme provides theme){
    MaterialTheme(colorScheme=scheme){
    Surface(color=theme.card,contentColor=theme.ink,modifier=Modifier.fillMaxSize()){
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(theme.background)).padding(horizontal=16.dp)){
        Row(Modifier.fillMaxWidth().padding(vertical=8.dp).background(theme.card,RoundedCornerShape(16.dp)).padding(12.dp),verticalAlignment=Alignment.CenterVertically){
            Text(l("Name"),Modifier.weight(1f),fontSize=24.sp,fontWeight=FontWeight.SemiBold)
            Text(kyivNow.toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),color=theme.accent)
        }
        Box(Modifier.weight(1f).then(if(page=="Home")Modifier else Modifier.background(theme.card,RoundedCornerShape(16.dp)))){
            when(page){
                "Home"->Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
                    NightScene(cat,event,now,l,animate,opt.pet,theme)
                    Panel{
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Text(l("Scale"),Modifier.weight(1f),fontWeight=FontWeight.Bold)
                            Action(l("Refresh"),enabled=!busy){reload++}
                        }
                        Text(l(opt.region.name)+" · "+listOf(group,date.toString()).filter{it.isNotBlank()}.joinToString(" · "))
                        key(opt.region,group,date){Fireflies(cells,if(day==0)kyivNow.hour*60+kyivNow.minute else null,cat,l,animate,opt.pet)}
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Action(l("Today"),active=day==0){day=0};Action(l("Tomorrow"),active=day==1){day=1}
                        }
                        summary(cells,l).forEach{Text(it)}
                        if(snap.cached && snap.saved>0)Text(l("Cache",Instant.ofEpochMilli(snap.saved).atZone(kyiv).format(stampFormat)),color=theme.accent)
                        Text(l("KyivTime")+(snap.schedule.stamp.takeIf{it.isNotEmpty()}?.let{" · "+l("Published",it)} ?: ""),fontSize=13.sp)
                    }
                    if(snap.schedule.notice.isNotBlank())Panel{
                        Action(l("Notice")){expanded=!expanded}
                        if(expanded)Text(snap.schedule.notice)
                    }
                    Action(l("Share")){
                        val text=shareToday(snap.schedule,group,Instant.now(),snap.issue,l)
                        c.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(l("Name"),text))
                        val send=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text)
                        c.startActivity(Intent.createChooser(send,l("Share")))
                    }
                }
                "Pack"->Checklist(l)
                else->if(battery)BatteryHelp(l){battery=false} else Preferences(opt,snap.schedule,l){battery=true}
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical=8.dp).background(theme.card,RoundedCornerShape(28.dp)).padding(4.dp)){
            for((name,icon) in listOf("Home" to "☾","Pack" to "✓","Settings" to "⚙")){
                Column(Modifier.weight(1f).background(if(page==name)theme.accentSoft else theme.card,RoundedCornerShape(20.dp))
                    .clickable {page=name;battery=false}.padding(vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Text(icon,color=if(page==name)theme.ink else theme.muted,fontSize=18.sp)
                    Text(l(name),fontSize=12.sp)
                }
            }
        }
    }
    }
    }
    }
}
@Composable fun Panel(content:@Composable ColumnScope.()->Unit){
    val theme=LocalColorTheme.current
    Column(Modifier.fillMaxWidth().background(theme.card,RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
}
@Composable fun Action(label:String,active:Boolean=false,enabled:Boolean=true,click:()->Unit){
    val theme=LocalColorTheme.current
    Box(Modifier.background(theme.accentSoft,RoundedCornerShape(14.dp)).then(if(active)Modifier.border(1.dp,theme.accent,RoundedCornerShape(14.dp)) else Modifier)
        .clickable(enabled=enabled,onClick=click).heightIn(min=44.dp).padding(horizontal=12.dp),contentAlignment=Alignment.Center){
        Text(label,color=if(!enabled)theme.muted else theme.ink)
    }
}
@Composable private fun Checklist(l:Strings){
    val c=LocalContext.current;val scope=rememberCoroutineScope()
    val saved by c.prefs.data.collectAsState(initial=emptyPreferences())
    Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text(l("Pack"),fontSize=23.sp)
        for(i in 1..4){
            val key=booleanPreferencesKey("check.$i")
            val checked=saved[key]==true
            Panel{Action((if(checked)"✓   " else "○   ")+l("Pack$i"),checked){scope.launch{c.prefs.edit{it[key]=it[key]!=true}}}}
        }
    }
}
@Composable private fun BatteryHelp(l:Strings,back:()->Unit){
    val c=LocalContext.current
    Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text(l("Battery"),fontSize=23.sp)
        Panel{Text(l("BatteryHelp"));Action(l("OpenInfo")){
            c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+c.packageName)))
        }}
        Action(l("Back"),click=back)
    }
}
@Composable private fun Preferences(opt:Options,s:Schedule,l:Strings,openBattery:()->Unit){
    val c=LocalContext.current.applicationContext;val scope=rememberCoroutineScope()
    var picker by rememberSaveable{mutableStateOf("")}
    var query by rememberSaveable{mutableStateOf("")}
    val taps=remember {ArrayDeque<Long>()}
    val change:(String,String)->Unit={k,v->scope.launch{c.prefs.edit{it[stringPreferencesKey(k)]=v}}}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        scope.launch{c.prefs.edit{it[booleanPreferencesKey("alerts")]=granted}}
        if(!granted) c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    val groups=s.orderedGroups()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(l("Settings"),Modifier.weight(1f).clickable {
                val t=SystemClock.elapsedRealtime()
                while(taps.isNotEmpty() && t-taps.first()>3000)taps.removeFirst()
                taps.addLast(t)
                if(taps.size>=7){scope.launch{c.prefs.edit{it[booleanPreferencesKey("unlocked")]=true}};taps.clear()}
            },style=MaterialTheme.typography.headlineSmall)
            
        }
        Panel {
            val fields=buildList{
                add("Region" to l(opt.region.name));if(groups.isNotEmpty())add("Group" to s.choose(opt.group))
                add("Pet" to l(opt.pet.name))
                add("Scene" to l(opt.scene.label))
                add("Language" to l(mapOf("en" to "English","uk" to "Ukrainian","ru" to "Russian").getValue(opt.lang)));add("Lead" to l("Minutes",opt.lead))
            }
            fields.forEach{(key,value)->
                Row(Modifier.fillMaxWidth().clickable {taps.clear();picker=key;query=""}.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
                    Text(l(key),Modifier.weight(1f));Text(value+"  ›",color=MaterialTheme.colorScheme.primary)
                }
            }
        }
        Panel{
            Text(l("Theme"),fontWeight=FontWeight.Bold)
            ThemeCarousel(opt,l){change("theme",it)}
        }
        Panel{
            Action((if(opt.motion)"✓  " else "○  ")+l("Motion"),active=opt.motion){
                scope.launch{c.prefs.edit{it[booleanPreferencesKey("motion")]=!opt.motion}}
            }
            Action(l(if(opt.alerts)"Disable" else "Enable"),active=opt.alerts){
                if(!opt.alerts && Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else scope.launch{c.prefs.edit{it[booleanPreferencesKey("alerts")]=!opt.alerts}}
            }
            Action(l("Battery"),click=openBattery)
        }
    }
    if(picker.isNotEmpty()){
        val options=when(picker){
            "Region"->regions.filter{r->words.getValue(r.name).any{it.contains(query,true)} || r.id.contains(query,true)}.map{it.id to l(it.name)}
            "Pet"->pets.map{it.id to l(it.name)}
            "Scene"->SceneMode.values().map{it.name to l(it.label)}
            "Group"->groups.map{it to it}
            "Language"->buildList{add("en" to "English");add("uk" to "Українська");if(opt.unlocked)add("ru" to "Русский")}
            else->listOf(5,10,15,20,30,45,60,90,120).map{it.toString() to l("Minutes",it)}
        }
        AlertDialog(onDismissRequest={picker=""},containerColor=LocalColorTheme.current.card,title={Text(l(picker))},text={
            Column{
                if(picker=="Region")OutlinedTextField(query,{query=it},singleLine=true,label={Text(l("SearchRegion"))})
                if(options.isEmpty())Text(l("SearchEmpty"))
                LazyColumn(Modifier.heightIn(max=360.dp)){items(options){(id,name)->
                    Text(name,Modifier.fillMaxWidth().clickable {
                        when(picker){
                            "Region"->change("region",id);"Group"->change("group."+opt.region.id,id)
                            "Pet"->change("pet",id)
                            "Scene"->change("scene",id)
                            "Language"->change("lang",id)
                            else->scope.launch{c.prefs.edit{it[intPreferencesKey("lead")]=id.toInt()}}
                        };picker=""
                    }.padding(12.dp))
                }}
            }
        },confirmButton={TextButton(onClick={picker=""}){Text(l("Back"))}})
    }
}

@Composable private fun ThemeCarousel(opt:Options,l:Strings,onSelect:(String)->Unit){
    val autoTheme=colorThemeAt(Instant.now(),opt.scene,"auto")
    val previews=listOf("auto" to autoTheme)+colorThemes.map { it.id to it }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        previews.forEach { (id,theme) ->
            val shape=RoundedCornerShape(12.dp)
            Column(Modifier.width(100.dp).clip(shape)
                .background(Brush.verticalGradient(theme.background))
                .then(if(opt.theme==id)Modifier.border(3.dp,theme.accent,shape) else Modifier)
                .clickable{onSelect(id)}.padding(8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Column(Modifier.fillMaxWidth().height(62.dp).background(theme.card,RoundedCornerShape(8.dp)).padding(7.dp),
                    verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Box(Modifier.fillMaxWidth(.7f).height(5.dp).background(theme.ink,RoundedCornerShape(4.dp)))
                    Box(Modifier.fillMaxWidth(.5f).height(4.dp).background(theme.muted,RoundedCornerShape(4.dp)))
                    Box(Modifier.fillMaxWidth().height(17.dp).background(theme.accentSoft,RoundedCornerShape(6.dp)),contentAlignment=Alignment.Center){
                        Box(Modifier.width(25.dp).height(4.dp).background(theme.accent,RoundedCornerShape(3.dp)))
                    }
                }
                Text(l(if(id=="auto")"ThemeAuto" else theme.name),Modifier.fillMaxWidth().background(theme.card,RoundedCornerShape(6.dp)).padding(4.dp),
                    color=theme.ink,fontSize=12.sp)
            }
        }
    }
}
