package com.kotyk.svitlyachok

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

class CatTest {
    private val date=LocalDate.parse("2026-12-12")
    private val l=Strings("uk")
    private val group="4.1"
    private val cells=IntArray(48){1}
    private val schedule=Schedule().apply{days[date]=mapOf(group to cells)}
    private fun kyivTime(time:String) = ZonedDateTime.of(date,LocalTime.parse(time),kyiv).toInstant()
    private fun cat(time:String):Cat? {
        val at=kyivTime(time)
        return catAt(schedule,group,at,current(schedule,group,at,l))
    }
    @Test fun longOutageAndWakeBoundary(){
        cells.fill(2,12,21) // 06:00–10:30 Kyiv
        assertEquals(Cat.SLEEP,cat("09:00:00"))
        assertEquals(Cat.SAD,cat("09:00:01"))
        assertEquals(Cat.SAD,cat("09:59:59"))
        assertEquals(Cat.WAKE,cat("10:00:00"))
        assertEquals(Cat.HAPPY,cat("10:30:00"))
    }
    @Test fun emergencyByNoticeAndImmediateRecovery(){
        schedule.notice="Графіки наразі не діють"
        assertEquals(Cat.CRY,cat("11:00:00"))
        schedule.notice=""
        assertEquals(Cat.HAPPY,cat("11:00:00"))
        cells.fill(2)
        schedule.problem="Regime"
        assertEquals(Cat.CRY,cat("02:00:00"))
        schedule.problem=""
        assertEquals(Cat.SLEEP,cat("02:00:00"))
    }
    @Test fun emergencyIsSilentWithoutConsentAndSurvivesOffline(){
        assertFalse(nextEmergencyLatch(false,"Regime",false))
        assertTrue(nextEmergencyLatch(false,"Regime",true))
        assertTrue(nextEmergencyLatch(true,"Regime",true))
        assertTrue(nextEmergencyLatch(true,"NoSource",true))
        assertFalse(nextEmergencyLatch(true,"",true))
    }
    @Test fun shareText(){
        cells.fill(2,36,44)
        val at=kyivTime("11:00:00")
        assertEquals("Світло: 18:00–22:00 немає",shareToday(schedule,group,at,"",l))
    }
}
