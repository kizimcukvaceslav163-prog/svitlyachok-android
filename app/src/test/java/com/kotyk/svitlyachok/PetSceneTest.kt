package com.kotyk.svitlyachok

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PetSceneTest {
    @Test fun petsAndLabels(){
        assertEquals(listOf("cat","dog","bear","mouse","penguin","fox","owl"),pets.map{it.id})
        assertEquals("cat",petById(null).id)
        assertEquals("cat",petById("invalid").id)
        for(pet in pets){
            assertEquals(pet,petById(pet.id))
            for(state in Cat.values()){
                assertEquals("pets/"+pet.id+"/"+state.name.lowercase()+".png",pet.asset(state))
            }
            for(code in listOf("en","uk","ru")){
                val l=Strings(code)
                val name=l(pet.name)
                assertTrue(name.isNotBlank())
                for(state in Cat.values())assertTrue(l(state.caption,name).contains(name))
                for(key in listOf("CatRest","CatUp"))assertTrue(l(key,"10",name).contains(name))
                assertTrue(l("PushEmergency",name).contains(name))
                for(mode in SceneMode.values())assertTrue(l(mode.label).isNotBlank())
            }
        }
    }

    @Test fun kyivPhases(){
        assertEquals(SceneMode.AUTO,sceneMode(null))
        assertEquals(SceneMode.AUTO,sceneMode("invalid"))
        for(mode in SceneMode.values())assertEquals(mode,sceneMode(mode.name))
        for(date in listOf(LocalDate.of(2026,6,21),LocalDate.of(2026,12,21))){
            val sun=sunTimes(date)
            fun auto(at:java.time.Instant)=sceneAt(at,SceneMode.AUTO)
            val noon=date.atTime(12,0).atZone(kyiv).toInstant()
            val midnight=date.atStartOfDay(kyiv).toInstant()
            assertEquals(ScenePhase.DAY,auto(noon))
            assertEquals(ScenePhase.NIGHT,auto(midnight))
            assertEquals(ScenePhase.DAY,sceneAt(midnight,SceneMode.DAY))
            assertEquals(ScenePhase.NIGHT,sceneAt(noon,SceneMode.NIGHT))
            assertEquals(ScenePhase.NIGHT,auto(sun.rise.minusSeconds(1801)))
            assertEquals(ScenePhase.DAWN,auto(sun.rise.minusSeconds(1800)))
            assertEquals(ScenePhase.DAWN,auto(sun.rise.plusSeconds(1799)))
            assertEquals(ScenePhase.DAY,auto(sun.rise.plusSeconds(1800)))
            assertEquals(ScenePhase.DAY,auto(sun.set.minusSeconds(1801)))
            assertEquals(ScenePhase.SUNSET,auto(sun.set.minusSeconds(1800)))
            assertEquals(ScenePhase.SUNSET,auto(sun.set.plusSeconds(1799)))
            assertEquals(ScenePhase.NIGHT,auto(sun.set.plusSeconds(1800)))
        }
    }
}
