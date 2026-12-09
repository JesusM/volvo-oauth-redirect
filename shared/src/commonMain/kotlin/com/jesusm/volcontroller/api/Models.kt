package com.jesusm.volcontroller.api

import kotlinx.serialization.Serializable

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
    val descriptions: Descriptions? = null,
    val images: Images? = null,
) {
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
internal data class DoorsStatus(val centralLock: StatusValue<String>? = null)

@Serializable
internal data class OdometerStatus(val odometer: StatusValue<Long>? = null)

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

data class VehicleStatus(
    val lockState: LockState,
    val odometer: StatusValue<Long>?,
)

enum class VehicleCommand(val path: String, val label: String) {
    LOCK("lock", "Lock"),
    UNLOCK("unlock", "Unlock"),
    CLIMATE_START("climatization-start", "Start climate"),
    CLIMATE_STOP("climatization-stop", "Stop climate"),
}
