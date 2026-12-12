package com.bxc.voidline.feature.camera

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera

/** Manual controls the device really supports, read from Camera2 characteristics. */
data class ManualCaps(
    val manualSensor: Boolean,
    val isoRange: IntRange?,
    val exposureRangeNs: LongRange?,
    val awbModes: Set<Int>,
    /** 0 = fixed focus (no manual focus). In diopters. */
    val minFocusDiopters: Float,
) {
    val isoOptions: List<Int> get() = isoRange?.let { r -> STANDARD_ISO.filter { it in r } }.orEmpty()
    val shutterOptions: List<Long> get() = exposureRangeNs?.let { r -> STANDARD_SHUTTER.filter { it in r } }.orEmpty()
    val focusOptions: List<FocusSetting> get() = buildList {
        add(FocusSetting.AF); add(FocusSetting.AFC)
        if (minFocusDiopters > 0f) MANUAL_FOCUS.filter { it.diopters <= minFocusDiopters }.forEach { add(it) }
    }
    val wbOptions: List<Int> get() = WB_ORDER.filter { it == CaptureRequest.CONTROL_AWB_MODE_AUTO || it in awbModes }

    companion object {
        val STANDARD_ISO = listOf(50, 100, 200, 400, 800, 1600, 3200, 6400)
        val STANDARD_SHUTTER = listOf(1_000_000L, 2_000_000L, 4_000_000L, 8_000_000L, 16_666_667L, 33_333_333L, 66_666_667L, 250_000_000L)
        val MANUAL_FOCUS = listOf(FocusSetting("MF ∞", false, 0f), FocusSetting("MF 2 m", false, 0.5f), FocusSetting("MF 0.5 m", false, 2f), FocusSetting("MF 0.2 m", false, 5f))
        val WB_ORDER = listOf(
            CaptureRequest.CONTROL_AWB_MODE_AUTO, CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT, CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,
            CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT, CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT,
        )
    }
}

data class FocusSetting(val label: String, val auto: Boolean, val diopters: Float, val continuousVideo: Boolean = false) {
    companion object {
        val AF = FocusSetting("AF", true, 0f)
        val AFC = FocusSetting("AF-C", true, 0f, continuousVideo = true)
    }
}

data class ManualSettings(
    val iso: Int? = null,
    val shutterNs: Long? = null,
    val focus: FocusSetting = FocusSetting.AF,
    val awb: Int = CaptureRequest.CONTROL_AWB_MODE_AUTO,
)

fun shutterLabel(ns: Long?): String = when {
    ns == null -> "Auto"
    ns >= 250_000_000L -> "1/4"
    else -> "1/" + Math.round(1_000_000_000.0 / ns)
}

fun wbLabel(mode: Int): String = when (mode) {
    CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT -> "Día"
    CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT -> "Nublado"
    CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT -> "Tungsteno"
    CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT -> "Fluor."
    else -> "Auto"
}

@OptIn(ExperimentalCamera2Interop::class)
fun readManualCaps(camera: Camera): ManualCaps {
    val info = Camera2CameraInfo.from(camera.cameraInfo)
    val caps = info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()
    val iso = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
    val exp = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
    return ManualCaps(
        manualSensor = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR),
        isoRange = iso?.let { it.lower..it.upper },
        exposureRangeNs = exp?.let { it.lower..it.upper },
        awbModes = (info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES) ?: intArrayOf()).toSet(),
        minFocusDiopters = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f,
    )
}

/** Applies the settings. Each call replaces the previous Camera2 options; Auto values fall back to CameraX defaults. */
@OptIn(ExperimentalCamera2Interop::class)
fun applyManual(camera: Camera, caps: ManualCaps, s: ManualSettings) {
    val b = CaptureRequestOptions.Builder()
    if (caps.manualSensor && (s.iso != null || s.shutterNs != null)) {
        b.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
        b.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, s.iso ?: caps.isoOptions.firstOrNull { it >= 400 } ?: 400)
        b.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, s.shutterNs ?: 16_666_667L)
    }
    if (s.awb != CaptureRequest.CONTROL_AWB_MODE_AUTO) b.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, s.awb)
    when {
        !s.focus.auto -> {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            b.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, s.focus.diopters)
        }
        s.focus.continuousVideo -> b.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
    }
    Camera2CameraControl.from(camera.cameraControl).setCaptureRequestOptions(b.build())
}
