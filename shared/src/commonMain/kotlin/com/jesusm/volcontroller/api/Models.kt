package com.jesusm.volcontroller.api

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

// Shapes of Volvo's Connected Vehicle API v2 responses, keeping only the fields the app uses.
// Every field is optional so a change on Volvo's side degrades the screen instead of breaking it.

@Serializable
internal data class DataEnvelope<T>(val data: T)

@Serializable
internal data class VehicleRef(val vin: String)

@Serializable
data class VehicleDetails(
    val vin: String,
    val modelYear: Int? = null,
    val fuelType: String? = null,
    val externalColour: String? = null,
    val batteryCapacityKWH: Double? = null,
    val descriptions: Descriptions? = null,
    val images: Images? = null,
) {
    /** Electric or plug-in hybrid, so the Energy API has data for it. */
    val isElectrified: Boolean get() = fuelType?.contains("ELECTRIC") == true

    @Serializable
    data class Descriptions(val model: String? = null)

    @Serializable
    data class Images(val exteriorImageUrl: String? = null)
}

@Serializable
data class StatusValue<T>(
    val value: T? = null,
    val unit: String? = null,
    val timestamp: String? = null,
)

@Serializable
data class DoorsStatus(
    val centralLock: StatusValue<String>? = null,
    val frontLeftDoor: StatusValue<String>? = null,
    val frontRightDoor: StatusValue<String>? = null,
    val rearLeftDoor: StatusValue<String>? = null,
    val rearRightDoor: StatusValue<String>? = null,
    val tailgate: StatusValue<String>? = null,
    val hood: StatusValue<String>? = null,
    val tankLid: StatusValue<String>? = null,
) {
    /** Names of the openings Volvo reports as OPEN or AJAR. */
    val open: List<String>
        get() = listOf(
            "Front left door" to frontLeftDoor, "Front right door" to frontRightDoor,
            "Rear left door" to rearLeftDoor, "Rear right door" to rearRightDoor,
            "Tailgate" to tailgate, "Hood" to hood, "Tank lid" to tankLid,
        ).filter { it.second?.value.isOpen() }.map { it.first }
}

@Serializable
data class WindowsStatus(
    val frontLeftWindow: StatusValue<String>? = null,
    val frontRightWindow: StatusValue<String>? = null,
    val rearLeftWindow: StatusValue<String>? = null,
    val rearRightWindow: StatusValue<String>? = null,
    val sunroof: StatusValue<String>? = null,
) {
    val open: List<String>
        get() = listOf(
            "Front left window" to frontLeftWindow, "Front right window" to frontRightWindow,
            "Rear left window" to rearLeftWindow, "Rear right window" to rearRightWindow,
            "Sunroof" to sunroof,
        ).filter { it.second?.value.isOpen() }.map { it.first }
}

private fun String?.isOpen() = this == "OPEN" || this == "AJAR"

@Serializable
internal data class OdometerStatus(val odometer: StatusValue<Long>? = null)

@Serializable
data class FuelStatus(
    val fuelAmount: StatusValue<Double>? = null,
    val batteryChargeLevel: StatusValue<Double>? = null,
)

@Serializable
data class TripStatistics(
    val distanceToEmptyTank: StatusValue<Double>? = null,
    val distanceToEmptyBattery: StatusValue<Double>? = null,
    val averageFuelConsumption: StatusValue<Double>? = null,
    val averageEnergyConsumption: StatusValue<Double>? = null,
    val averageSpeed: StatusValue<Double>? = null,
    val tripMeterManual: StatusValue<Double>? = null,
    val tripMeterAutomatic: StatusValue<Double>? = null,
)

@Serializable
internal data class AvailableCommand(val command: String? = null, val href: String? = null)

@Serializable
internal data class CommandAccessibility(val availabilityStatus: AvailabilityStatus? = null)

@Serializable
data class AvailabilityStatus(
    /** AVAILABLE, UNAVAILABLE or UNSPECIFIED. */
    val value: String? = null,
    /** NO_INTERNET, POWER_SAVING_MODE, CAR_IN_USE or UNSPECIFIED. */
    val unavailableReason: String? = null,
    val timestamp: String? = null,
) {
    val isUnavailable: Boolean get() = value == "UNAVAILABLE"
}

/** One data point of the Energy API: `status` is OK with a value, or ERROR when the car does not report it. */
@Serializable
internal data class EnergyResource(
    val status: String? = null,
    val value: JsonPrimitive? = null,
    val unit: String? = null,
    val updatedAt: String? = null,
)

data class EnergyState(
    val batteryChargeLevel: Double? = null,
    val electricRange: Double? = null,
    val rangeUnit: String? = null,
    val chargerConnectionStatus: String? = null,
    val chargingStatus: String? = null,
    val chargingType: String? = null,
    val chargingPowerWatts: Double? = null,
    val minutesToTarget: Double? = null,
    val targetBatteryChargeLevel: Double? = null,
)

@Serializable
data class CommandResult(
    val vin: String? = null,
    /** For example COMPLETED, DELIVERED, REJECTED, TIMEOUT or CAR_OFFLINE. */
    val invokeStatus: String? = null,
    val message: String? = null,
) {
    val succeeded: Boolean get() = invokeStatus == "COMPLETED" || invokeStatus == "DELIVERED"
}

enum class LockState { LOCKED, UNLOCKED, UNKNOWN }

/** What the car reported. Each part is null when its endpoint failed or the car does not support it. */
data class VehicleStatus(
    val lockState: LockState,
    val odometer: StatusValue<Long>? = null,
    val doors: DoorsStatus? = null,
    val windows: WindowsStatus? = null,
    val fuel: FuelStatus? = null,
    val statistics: TripStatistics? = null,
    val energy: EnergyState? = null,
    val availability: AvailabilityStatus? = null,
    /** Commands this car accepts; null when the list could not be read, so every command is offered. */
    val supportedCommands: Set<VehicleCommand>? = null,
) {
    fun supports(command: VehicleCommand): Boolean = supportedCommands?.contains(command) ?: true
}

enum class VehicleCommand(val path: String, val label: String) {
    LOCK("lock", "Lock"),
    UNLOCK("unlock", "Unlock"),
    CLIMATE_START("climatization-start", "Start climate"),
    CLIMATE_STOP("climatization-stop", "Stop climate"),
    FLASH("flash", "Flash lights"),
    HONK_FLASH("honk-flash", "Honk & flash"),
    ;

    companion object {
        fun fromPath(path: String): VehicleCommand? = entries.firstOrNull { it.path == path }
    }
}
