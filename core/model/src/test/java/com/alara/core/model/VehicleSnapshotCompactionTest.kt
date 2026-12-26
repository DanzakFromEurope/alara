package com.alara.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class VehicleSnapshotCompactionTest {

    private fun snap(
        ts: Long,
        mileage: Long = 12617,
        soc: Double = 38.0,
        range: Double = 210.0,
        temp: Double? = null,
        ac: Boolean = false,
    ) = VehicleSnapshot(
        ts = ts,
        mileageKm = mileage,
        fuelPercent = soc,
        socPercent = soc,
        rangeKm = range,
        outsideTempC = temp,
        acActive = ac,
    )

    @Test
    fun collapsesLongParkedPlateauToFirstAndLast() {
        val raw = (1L..50L).map { i -> snap(ts = i * 1_000L) }
        val compacted = raw.compactConsecutiveDuplicates()
        assertEquals(2, compacted.size)
        assertEquals(1_000L, compacted.first().ts)
        assertEquals(50_000L, compacted.last().ts)
    }

    @Test
    fun preservesEveryDistinctStateChangeBetweenPlateaus() {
        val raw = listOf(
            snap(ts = 1, mileage = 100, soc = 80.0),
            snap(ts = 2, mileage = 100, soc = 80.0),
            snap(ts = 3, mileage = 100, soc = 80.0),
            snap(ts = 4, mileage = 110, soc = 75.0),
            snap(ts = 5, mileage = 110, soc = 75.0),
            snap(ts = 6, mileage = 110, soc = 75.0),
            snap(ts = 7, mileage = 110, soc = 75.0, temp = 5.5),
        )
        val compacted = raw.compactConsecutiveDuplicates()
        assertEquals(listOf(1L, 3L, 4L, 6L, 7L), compacted.map { it.ts })
    }

    @Test
    fun leavesShortListsUntouched() {
        assertEquals(emptyList<VehicleSnapshot>(), emptyList<VehicleSnapshot>().compactConsecutiveDuplicates())
        val two = listOf(snap(ts = 10), snap(ts = 20))
        assertEquals(two, two.compactConsecutiveDuplicates())
    }
}
