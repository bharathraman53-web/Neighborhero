package com.neighborhero.neighborhero.data.repository

import android.util.Log
import com.neighborhero.neighborhero.data.model.SosEmergency
import com.neighborhero.neighborhero.data.network.ApiResponse
import com.neighborhero.neighborhero.data.network.NeighborHeroApiService
import com.neighborhero.neighborhero.data.network.NetworkClient
import com.neighborhero.neighborhero.data.network.dto.CreateSosEmergencyDto
import com.neighborhero.neighborhero.data.network.dto.RegisterFcmTokenDto
import com.neighborhero.neighborhero.data.network.dto.SosEmergencyDto
import com.neighborhero.neighborhero.data.network.dto.SosLiveLocationDto
import com.neighborhero.neighborhero.data.network.dto.SosReportProblemDto
import com.neighborhero.neighborhero.data.network.dto.UpdateLiveLocationDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import retrofit2.Response

class SosEmergencyRepository(
    private val apiService: NeighborHeroApiService = NetworkClient.getService()
) {
    companion object {
        private const val TAG = "SosEmergencyRepo"
    }

    suspend fun createEmergency(
        description: String,
        latitude: Double,
        longitude: Double,
        address: String? = null
    ): Result<SosEmergency> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.createEmergency(
                CreateSosEmergencyDto(
                    description = description,
                    latitude = latitude,
                    longitude = longitude,
                    address = address
                )
            )
            if (response.isSuccessful && response.body()?.success == true) {
                val data = response.body()?.data?.toDomain()
                if (data != null) {
                    Result.success(data)
                } else {
                    Result.failure(Exception("Failed to parse created emergency data"))
                }
            } else {
                val errorMsg = response.body()?.message
                    ?: response.errorBody()?.string()
                    ?: "Error creating SOS emergency (${response.code()})"
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error creating emergency: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun getActiveEmergencies(
        lat: Double? = null,
        lng: Double? = null,
        radius: Double? = null
    ): Result<List<SosEmergency>> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.getActiveEmergencies(lat, lng, radius)
            if (response.isSuccessful && response.body()?.success == true) {
                val list = response.body()?.data?.map { it.toDomain() } ?: emptyList()
                Result.success(list)
            } else {
                val errorMsg = response.body()?.message ?: "Failed to fetch active emergencies"
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching active emergencies: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun getEmergencyById(id: String): Result<SosEmergency> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.getEmergencyById(id)
            if (response.isSuccessful && response.body()?.success == true) {
                val data = response.body()?.data?.toDomain()
                if (data != null) {
                    Result.success(data)
                } else {
                    Result.failure(Exception("Emergency '$id' not found"))
                }
            } else {
                val errorMsg = response.body()?.message ?: "Failed to load emergency details"
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching emergency $id: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun respondToEmergency(id: String): Result<SosEmergency> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.respondToEmergency(id)
            if (response.isSuccessful && response.body()?.success == true) {
                val data = response.body()?.data?.toDomain()
                if (data != null) {
                    Result.success(data)
                } else {
                    Result.failure(Exception("Failed to respond to emergency"))
                }
            } else {
                val errorMsg = response.body()?.message
                    ?: if (response.code() == 409) "This emergency has already been claimed by another helper."
                    else "Failed to respond to emergency (${response.code()})"
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error responding to emergency $id: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun resolveEmergency(id: String): Result<SosEmergency> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.resolveEmergency(id)
            if (response.isSuccessful && response.body()?.success == true) {
                val data = response.body()?.data?.toDomain()
                if (data != null) {
                    Result.success(data)
                } else {
                    Result.failure(Exception("Failed to resolve emergency"))
                }
            } else {
                val errorMsg = response.body()?.message ?: "Failed to resolve emergency (${response.code()})"
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving emergency $id: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun cancelEmergency(id: String): Result<SosEmergency> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.cancelEmergency(id)
            if (response.isSuccessful && response.body()?.success == true) {
                val data = response.body()?.data?.toDomain()
                if (data != null) {
                    Result.success(data)
                } else {
                    Result.failure(Exception("Failed to cancel emergency"))
                }
            } else {
                val errorMsg = response.body()?.message ?: "Failed to cancel emergency (${response.code()})"
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error cancelling emergency $id: ${e.message}", e)
            Result.failure(e)
        }
    }

    private suspend fun executeEmergencyAction(
        fallbackMsg: String,
        call: suspend () -> Response<ApiResponse<SosEmergencyDto>>
    ): Result<SosEmergency> = withContext(Dispatchers.IO) {
        try {
            val response = call()
            if (response.isSuccessful && response.body()?.success == true) {
                val data = response.body()?.data?.toDomain()
                if (data != null) {
                    Result.success(data)
                } else {
                    Result.failure(Exception(fallbackMsg))
                }
            } else {
                val parsedErr = try {
                    val raw = response.errorBody()?.string()
                    if (!raw.isNullOrBlank()) JSONObject(raw).optString("message").takeIf { it.isNotBlank() } else null
                } catch (_: Exception) {
                    null
                }
                val errorMsg = response.body()?.message ?: parsedErr ?: "$fallbackMsg (${response.code()})"
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Log.e(TAG, "$fallbackMsg: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun getMyActiveEmergency(): Result<SosEmergency?> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.getMyActiveEmergency()
            if (response.isSuccessful && response.body()?.success == true) {
                Result.success(response.body()?.data?.toDomain())
            } else {
                Result.failure(Exception(response.body()?.message ?: "Failed to check active SOS"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking my active SOS: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun markOnTheWay(id: String): Result<SosEmergency> =
        executeEmergencyAction("Failed to mark On The Way") { apiService.markSosOnTheWay(id) }

    suspend fun markArrived(id: String): Result<SosEmergency> =
        executeEmergencyAction("Failed to mark Arrived") { apiService.markSosArrived(id) }

    suspend fun completeEmergency(id: String): Result<SosEmergency> =
        executeEmergencyAction("Failed to mark SOS as completed") { apiService.completeSosEmergency(id) }

    suspend fun confirmCompletion(id: String): Result<SosEmergency> =
        executeEmergencyAction("Failed to confirm help received") { apiService.confirmSosCompletion(id) }

    suspend fun reportProblem(id: String, reason: String): Result<SosEmergency> =
        executeEmergencyAction("Failed to report problem") {
            apiService.reportSosProblem(id, SosReportProblemDto(reason))
        }

    suspend fun updateLiveLocation(
        id: String,
        latitude: Double,
        longitude: Double,
        accuracy: Double? = null,
        speed: Double? = null,
        heading: Double? = null
    ): Result<SosLiveLocationDto> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.updateSosLiveLocation(
                id,
                UpdateLiveLocationDto(
                    latitude = latitude,
                    longitude = longitude,
                    accuracy = accuracy,
                    speed = speed,
                    heading = heading
                )
            )
            if (response.isSuccessful && response.body()?.success == true && response.body()?.data != null) {
                Result.success(response.body()!!.data!!)
            } else {
                Result.failure(Exception(response.body()?.message ?: "Failed to update SOS location (${response.code()})"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error updating SOS live location: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun getLiveLocation(id: String): Result<SosLiveLocationDto> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.getSosLiveLocation(id)
            if (response.isSuccessful && response.body()?.success == true && response.body()?.data != null) {
                Result.success(response.body()!!.data!!)
            } else {
                Result.failure(Exception(response.body()?.message ?: "Failed to fetch SOS location (${response.code()})"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching SOS live location: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun stopLiveLocation(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.stopSosLiveLocation(id)
            if (response.isSuccessful) Result.success(Unit)
            else Result.failure(Exception("Failed to stop SOS location"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun registerFcmToken(fcmToken: String, deviceName: String? = null): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.registerFcmToken(
                RegisterFcmTokenDto(
                    fcmToken = fcmToken,
                    deviceType = "android",
                    deviceName = deviceName
                )
            )
            if (response.isSuccessful && response.body()?.success == true) {
                Result.success(Unit)
            } else {
                Result.failure(Exception(response.body()?.message ?: "Failed to register FCM token"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error registering FCM token: ${e.message}", e)
            Result.failure(e)
        }
    }
}
