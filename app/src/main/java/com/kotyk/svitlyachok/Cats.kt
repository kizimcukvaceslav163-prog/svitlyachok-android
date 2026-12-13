package com.kotyk.svitlyachok

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.time.Duration
import java.time.Instant

enum class Cat(val asset: String, val caption: String) {
    SLEEP("sleep","Sleep"), WAKE("wake","Wake"), HAPPY("happy","Happy"), SAD("sad","Sad"), CRY("cry","Cry")
}

fun catAt(schedule: Schedule, group: String, at: Instant, event: Current): Cat? {
    if (event.warning == "Regime") return Cat.CRY
    if (event.state == 1) return Cat.HAPPY
    if (event.state != 2) return null
    if (event.targetState == 1 && event.target != null &&
        !event.target.isAfter(at.plusSeconds(1800))) return Cat.WAKE
    // Check the actual elapsed time, including midnight and Kyiv DST changes.
    val earliest = at.minusSeconds(10800)
    val first = Math.floorDiv(earliest.epochSecond,1800) * 1800
    val allOff = (first..at.epochSecond step 1800).all {
        val local=Instant.ofEpochSecond(it).atZone(kyiv)
        schedule.slots(local.toLocalDate(),group)[local.hour*2+local.minute/30]==2
    }
    if (!allOff) return Cat.SLEEP
    if (earliest == Instant.ofEpochSecond(first)) {
        val prior=earliest.minusSeconds(1).atZone(kyiv)
        if (schedule.slots(prior.toLocalDate(),group)[prior.hour*2+prior.minute/30]!=2) return Cat.SLEEP
    }
    return Cat.SAD
}

fun countdown(at: Instant, target: Instant, l: Strings): String {
    val n=((Duration.between(at,target).toMillis()+59999)/60000).coerceAtLeast(0)
    return if(n>=60) l("CountdownHM",n/60,n%60) else l("CountdownM",n)
}

fun shareToday(s: Schedule, group: String, at: Instant, issue: String, l: Strings): String {
    val cells=s.slots(at.atZone(kyiv).toLocalDate(),group)
    val warning=current(s,group,at,l,issue).warning
    if(warning=="Regime") return l("ShareLight",l("Regime"))
    val parts=mutableListOf<String>()
    var start=0
    while(start<48){
        var end=start+1
        while(end<48 && cells[end]==cells[start]) end++
        if(cells[start]!=1) parts+=clock(start)+"–"+clock(end)+" "+l(when(cells[start]){
            2->"ShareOff";3->"ShareMaybe";else->"Unknown"
        })
        start=end
    }
    val text=when {
        cells.all{it==0}->l("NoPublished")
        parts.isEmpty()->l("NoOutages")
        else->parts.joinToString(", ")
    }
    return l("ShareLight",text) + if(warning.isEmpty()) "" else " · "+l(warning)
}

object Sprites {
    private val loaded=mutableMapOf<String,Bitmap?>()
    @Synchronized fun get(context: Context, pet: Pet, cat: Cat?): Bitmap? {
        if(cat==null) return null
        val path=pet.asset(cat)
        if(path in loaded)return loaded[path]
        return loaded.getOrPut(path){
            runCatching { context.assets.open(path).use { BitmapFactory.decodeStream(it) } }.getOrNull()
        }
    }
}
