package com.kotyk.svitlyachok

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.*
import androidx.glance.*
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.layout.*
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.*
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.flow.first
import java.time.Instant


private val revision=longPreferencesKey("revision")
suspend fun refreshWidgets(c:Context){
    val widget=PowerWidget()
    GlanceAppWidgetManager(c).getGlanceIds(PowerWidget::class.java).forEach { id ->
        updateAppWidgetState(c,id){it[revision]=System.nanoTime()}
        widget.update(c,id)
    }
}
class WidgetReceiver:GlanceAppWidgetReceiver(){override val glanceAppWidget=PowerWidget()}
class PowerWidget:GlanceAppWidget(){
    override val stateDefinition=PreferencesGlanceStateDefinition
    override suspend fun provideGlance(context:Context,id:GlanceId){
        val initial=context.options().first()
        val cached=Repository.load(context,initial.region)
        provideContent {
            val opt by remember(context){context.options()}.collectAsState(initial)
            val tick=currentState<Preferences>()[revision]
            val snap by produceState(cached,tick,opt.region){value=Repository.load(context,opt.region)}
            val l=Strings(opt.lang)
            val now=Instant.now()
            val group=snap.schedule.choose(opt.group)
            val event=current(snap.schedule,group,now,l,snap.issue)
            val bitmap=Sprites.get(context,catAt(snap.schedule,group,now,event))
            val ink=ColorProvider(Color(0xffffd58a))
            Column(GlanceModifier.fillMaxSize().background(Color(0xff0e0e14))
                .clickable(actionStartActivity(android.content.Intent(context,MainActivity::class.java))).padding(8.dp)){
                Row(verticalAlignment=Alignment.Vertical.CenterVertically){
                    if(bitmap!=null) Image(ImageProvider(bitmap),null,GlanceModifier.size(52.dp))
                    else Box(GlanceModifier.size(52.dp).background(Color(0xff3a3a48))){}
                    Spacer(GlanceModifier.width(8.dp))
                    Text(event.title,style=TextStyle(color=ink,fontSize=15.sp,fontWeight=FontWeight.Bold))
                }
                if(event.target!=null) Text(event.upcoming+" · "+countdown(now,event.target,l),style=TextStyle(color=ink,fontSize=13.sp))
                Text(l(opt.region.name)+"  "+snap.schedule.choose(opt.group),style=TextStyle(color=ink,fontSize=12.sp))
            }
        }
    }
}
