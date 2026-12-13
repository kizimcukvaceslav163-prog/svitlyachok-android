package com.kotyk.svitlyachok

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.datastore.preferences.core.*
import androidx.work.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.concurrent.TimeUnit

const val EMERGENCY="emergency"
const val CHANNEL="power-transitions"
class FireflyApp:Application(){
    override fun onCreate(){
        super.onCreate()
        val lang=if(resources.configuration.locales[0].language=="uk")"uk" else "en"
        channel(Strings(lang))
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("check-schedule",ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(15,TimeUnit.MINUTES).build())
    }
}
fun Context.channel(l:Strings){
    getSystemService(NotificationManager::class.java)?.createNotificationChannels(listOf(
        NotificationChannel(CHANNEL,l("Notify"),NotificationManager.IMPORTANCE_DEFAULT),
        NotificationChannel(EMERGENCY,l("EmergencyChannel"),NotificationManager.IMPORTANCE_HIGH)
    ))
}
private val alertMutex=Mutex()
private const val pendingName="next-transition"
suspend fun reconcile(c:Context,opt:Options,snap:Snapshot){
    alertMutex.withLock {
        if(c.options().first()!=opt)return
        val latest=Repository.load(c,opt.region)
        if(latest.saved!=snap.saved || latest.issue!=snap.issue || latest.schedule.notice!=snap.schedule.notice)return
        val l=Strings(opt.lang);c.channel(l)
        val group=snap.schedule.choose(opt.group)
        val now=Instant.now()
        val event=current(snap.schedule,group,now,l,snap.issue)
        val target=event.target
        val wm=WorkManager.getInstance(c)
        if(!snap.cached) emergencyAlert(c,opt,event,l)
        if(!opt.alerts) {wm.cancelUniqueWork(pendingName);return}
        if(snap.cached || event.targetState !in 1..2 || target==null || !target.isAfter(now)){
            wm.cancelUniqueWork(pendingName);return
        }
        val key=listOf(opt.region.id,group,target.epochSecond,event.targetState).joinToString("/")
        val due=target.minusSeconds(opt.lead*60L)
        if(due.isAfter(now)){
            val work=OneTimeWorkRequestBuilder<SyncWorker>()
                .setInitialDelay(due.toEpochMilli()-now.toEpochMilli(),TimeUnit.MILLISECONDS)
                .setInputData(workDataOf("dueKey" to key)).build()
            wm.enqueueUniqueWork(pendingName,ExistingWorkPolicy.REPLACE,work)
            return
        }
        val manager=c.getSystemService(NotificationManager::class.java) ?: return
        if(!manager.areNotificationsEnabled() || manager.getNotificationChannel(CHANNEL)?.importance==NotificationManager.IMPORTANCE_NONE)return
        if(Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return
        val seenKey=stringSetPreferencesKey("delivered")
        val seen=c.prefs.data.first()[seenKey].orEmpty()
        if(key in seen)return
        val open=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val minutes=((target.toEpochMilli()-now.toEpochMilli()+59999)/60000).coerceAtLeast(1)
        val note=NotificationCompat.Builder(c,CHANNEL).setSmallIcon(R.drawable.bolt)
            .setContentTitle(event.upcoming).setContentText(l("CountdownM",minutes)+" · "+l(opt.region.name)+" "+group)
            .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true).build()
        manager.notify(key,1,note)
        c.prefs.edit { p -> p[seenKey]=seen.filter { (it.split('/').getOrNull(2)?.toLongOrNull()?:0)>now.epochSecond-172800 }.toSet()+key }
    }
}
// Preserve the episode across network errors and after process restart.
internal fun nextEmergencyLatch(previous:Boolean,warning:String,canSend:Boolean): Boolean = when(warning){
    "Regime" -> previous || canSend
    "" -> false
    else -> previous
}
private suspend fun emergencyAlert(c:Context,opt:Options,event:Current,l:Strings){
    val manager=c.getSystemService(NotificationManager::class.java) ?: return
    val latch=booleanPreferencesKey("emergency."+opt.region.id)
    val previous=c.prefs.data.first()[latch]==true
    val allowed=opt.alerts && manager.areNotificationsEnabled() &&
        manager.getNotificationChannel(EMERGENCY)?.importance!=NotificationManager.IMPORTANCE_NONE &&
        (Build.VERSION.SDK_INT<33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
    val next=nextEmergencyLatch(previous,event.warning,allowed)
    if(next==previous)return
    if(next){
        val open=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify("emergency."+opt.region.id,2,NotificationCompat.Builder(c,EMERGENCY)
            .setSmallIcon(R.drawable.bolt).setContentTitle(l("Name")).setContentText(l("PushEmergency",l(opt.pet.name)))
            .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true).build())
    }else manager.cancel("emergency."+opt.region.id,2)
    c.prefs.edit {it[latch]=next}
}
class SyncWorker(c:Context,params:WorkerParameters):CoroutineWorker(c,params){
    override suspend fun doWork():Result{
        val c=applicationContext
        val opt=c.options().first()
        val snap=Repository.refresh(c,opt.region)
        refreshWidgets(c)
        reconcile(c,opt,snap)
        return Result.success()
    }
}
