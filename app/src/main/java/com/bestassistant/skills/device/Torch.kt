package com.bestassistant.skills.device

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.util.Log

/** The back camera's flash, tracked through the system callback so "toggle" knows the state. */
class Torch(context: Context) {
    private val camera = context.getSystemService(CameraManager::class.java)

    private val cameraId: String? by lazy {
        runCatching {
            val withFlash = camera.cameraIdList.filter {
                camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            withFlash.firstOrNull {
                camera.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: withFlash.firstOrNull()
        }.getOrNull()
    }

    @Volatile
    var isOn = false
        private set

    init {
        runCatching {
            camera.registerTorchCallback(
                object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(id: String, enabled: Boolean) {
                        if (id == cameraId) isOn = enabled
                    }
                },
                Handler(Looper.getMainLooper()),
            )
        }
    }

    fun set(on: Boolean): Boolean {
        val id = cameraId ?: return false
        return runCatching { camera.setTorchMode(id, on) }
            .onSuccess { isOn = on }
            .onFailure { Log.w("Torch", "setTorchMode failed", it) }
            .isSuccess
    }
}
