package com.kotyk.svitlyachok

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.Instant
import kotlin.math.sin

@Composable private fun phase(enabled:Boolean,duration:Int):State<Float>{
    if(!enabled)return remember { mutableFloatStateOf(0f) }
    return rememberInfiniteTransition(label="scene").animateFloat(0f,1f,
        infiniteRepeatable(tween(duration,easing=LinearEasing)),label="phase")
}

internal fun ScenePhase.skyColors() = when(this){
    ScenePhase.DAWN -> listOf(Color(0xff2a2740),Color(0xff7a4f6b),Color(0xfff2b48c))
    ScenePhase.DAY -> listOf(Color(0xff8ec5f0),Color(0xffcfe9fb),Color(0xfff6f2e6))
    ScenePhase.SUNSET -> listOf(Color(0xff2b1d3d),Color(0xff9a4a6e),Color(0xfff5a46a))
    ScenePhase.NIGHT -> listOf(Night,Color(0xff19182b),Color(0xff352a40))
}
internal fun ScenePhase.foreground() = if(this==ScenePhase.NIGHT) Ink else Color(0xff171719)

@Composable private fun PetSprite(pet:Pet,cat:Cat?,modifier:Modifier){
    val context=LocalContext.current
    val bitmap=remember(pet,cat,context){Sprites.get(context,pet,cat)?.asImageBitmap()}
    if(bitmap!=null)Image(bitmap,null,modifier)
    else Box(modifier.background(Color(0xff514659),RoundedCornerShape(40)))
}

@Composable fun NightScene(cat:Cat?,event:Current,now:Instant,l:Strings,animate:Boolean,pet:Pet,sky:ScenePhase){
    val name=l(pet.name)
    val ink=sky.foreground()
    val accent=if(sky==ScenePhase.NIGHT) Gold else ink
    val breath=phase(animate && cat!=null,3000)
    val tear=phase(animate && cat==Cat.CRY,820)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(Brush.verticalGradient(sky.skyColors()))){
        Box(Modifier.fillMaxWidth().height(155.dp),contentAlignment=Alignment.BottomCenter){
            Canvas(Modifier.fillMaxSize()){
                if(sky==ScenePhase.NIGHT || sky==ScenePhase.DAWN)for(i in 0..44){
                    val x=((i*71+13)%233)/233f*size.width
                    val y=((i*43+7)%109)/109f*size.height
                    drawCircle(Gold.copy(alpha=.4f+(i%4)*.12f),(.7f+i%3*.3f).dp.toPx(),Offset(x,y))
                }
                if(sky==ScenePhase.NIGHT){
                    val moon=Offset(size.width*.79f,size.height*.27f)
                    drawCircle(Gold,17.dp.toPx(),moon);drawCircle(Color(0xff262035),15.dp.toPx(),moon+Offset(7.dp.toPx(),-4.dp.toPx()))
                }
                val hill=Path().apply{
                    moveTo(0f,size.height*.85f)
                    cubicTo(size.width*.3f,size.height*.55f,size.width*.64f,size.height*1.12f,size.width,size.height*.73f)
                    lineTo(size.width,size.height);lineTo(0f,size.height);close()
                }
                drawPath(hill,if(sky==ScenePhase.NIGHT) Color(0xff2b2436) else sky.skyColors().last())
            }
            Box(Modifier.size(132.dp,118.dp).graphicsLayer {
                val f=if(animate)sin(breath.value*Math.PI*2).toFloat() else 0f
                scaleX=1f+.012f*f;scaleY=1f+.022f*f
                rotationZ=if(cat==Cat.CRY)5f else 0f
                transformOrigin=TransformOrigin(.5f,1f)
            }){
                PetSprite(pet,cat,Modifier.fillMaxSize())
                if(cat==Cat.CRY)Canvas(Modifier.fillMaxSize()){
                    for((index,x) in listOf(.405f,.605f).withIndex()){
                        val progress=if(animate)(tear.value+.5f*index)%1f else 0f
                        drawCircle(Color(0xffb5daff).copy(alpha=1f-progress),2.dp.toPx(),
                            Offset(size.width*x,size.height*(.50f+progress*.15f)))
                    }
                }
            }
        }
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
            Text(l("Now"),color=accent)
            Text(event.title,color=ink,fontSize=24.sp,fontWeight=FontWeight.SemiBold)
            cat?.let{Text(l(it.caption,name),color=ink)}
            event.target?.let{target->
                val remaining=countdown(now,target,l)
                Text(if(event.targetState==3)event.upcoming+" · "+remaining
                    else l(if(event.targetState==1)"CatUp" else "CatRest",remaining,name),color=accent)
                Text(event.tip,color=ink,fontSize=14.sp)
            }
        }
    }
}
@Composable fun Fireflies(cells:IntArray,marker:Int?,cat:Cat?,l:Strings,animate:Boolean,pet:Pet){
    val twinkle=phase(animate,2400)
    var width by remember { mutableFloatStateOf(1f) }
    var selected by remember{mutableIntStateOf(-1)}
    val colors=listOf(Color(0xff929298),Gold,Color(0xff3a3a48),Lilac)
    val index=if(selected>=0)selected else (marker ?: 0)/30
    val describe=clock(index)+"–"+clock(index+1)+" · "+l(stateKeys[cells[index]])
    BoxWithConstraints(Modifier.fillMaxWidth().height(54.dp)
        .onSizeChanged { width = it.width.toFloat() }
        .semantics {contentDescription=l("Scale")+". "+describe
            setProgress{v->selected=v.toInt().coerceIn(0,47);true}
            progressBarRangeInfo=ProgressBarRangeInfo(index.toFloat(),0f..47f,46)
        }.pointerInput(Unit){
            detectTapGestures{selected=(it.x * 48 / width).toInt().coerceIn(0,47)}
        }){
        Canvas(Modifier.fillMaxSize()){
            val w=size.width/48
            cells.forEachIndexed{i,state->
                val center=Offset(w*(i+.5f),size.height*.79f)
                val radius=(w*.38f).coerceAtLeast(1f)
                if(state==1){
                    val light=.19f+.06f*sin((twinkle.value+i*.21f)*2*Math.PI).toFloat()
                    drawCircle(Gold.copy(alpha=light),radius*1.9f,center)
                }
                drawCircle(colors[state],radius,center)
                if(i==selected)drawCircle(Ink,1.dp.toPx(),center+Offset(0f,radius+3.dp.toPx()))
            }
        }
        if(marker!=null){
            val left=(maxWidth*(marker/1440f)-9.dp).coerceIn(0.dp,(maxWidth-18.dp).coerceAtLeast(0.dp))
            PetSprite(pet,cat ?: Cat.HAPPY,Modifier.offset(x=left,y=16.dp).size(18.dp))
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        listOf("00","06","12","18","24").forEach{Text(it,fontSize=12.sp)}
    }
    if(selected>=0)Text(describe,color=Lilac)
}
