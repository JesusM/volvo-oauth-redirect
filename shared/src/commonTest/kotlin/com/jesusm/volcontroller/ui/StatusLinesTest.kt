package com.jesusm.volcontroller.ui

import com.jesusm.volcontroller.api.EnergyState
import com.jesusm.volcontroller.api.FuelStatus
import com.jesusm.volcontroller.api.LockState
import com.jesusm.volcontroller.api.StatusValue
import com.jesusm.volcontroller.api.TripStatistics
import com.jesusm.volcontroller.api.VehicleStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class StatusLinesTest {
    @Test
    fun chargingCarShowsBatteryRangeAndSession() {
        val status = VehicleStatus(
            lockState = LockState.LOCKED,
            energy = EnergyState(
                batteryChargeLevel = 64.0,
                targetBatteryChargeLevel = 90.0,
                electricRange = 250.0,
                rangeUnit = "km",
                chargingStatus = "CHARGING",
                chargingType = "AC",
                chargingPowerWatts = 11000.0,
                minutesToTarget = 95.0,
            ),
        )
        assertEquals(
            listOf("Battery 64 % (target 90 %)", "Electric range 250 km", "Charging · AC · 11 kW · 1 h 35 min left"),
            energyLines(status),
        )
    }

    @Test
    fun fuelCarFallsBackToConnectedVehicleData() {
        val status = VehicleStatus(
            lockState = LockState.UNKNOWN,
            odometer = StatusValue(value = 12345L, unit = "km"),
            fuel = FuelStatus(fuelAmount = StatusValue(value = 31.0, unit = "liters")),
            statistics = TripStatistics(
                distanceToEmptyTank = StatusValue(value = 420.0, unit = "km"),
                averageFuelConsumption = StatusValue(value = 6.25, unit = "l/100km"),
            ),
        )
        assertEquals(listOf("Fuel 31 liters", "Fuel range 420 km"), energyLines(status))
        assertEquals(listOf("Odometer 12345 km", "Average 6.3 l/100km"), tripLines(status))
    }
}
