package com.bxc.voidline.feature.camera

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Device capabilities queried from CameraX (Camera Core). */
data class CameraCaps(
    val hasFront: Boolean,
    val hasBack: Boolean,
    val evSupported: Boolean,
    val evRange: IntRange,
    val maxZoom: Float,
    val manual: ManualCaps,
)

/** Real CameraX preview. Binds Preview + ImageCapture to the lifecycle. */
@Composable
fun CameraPreview(
    modifier: Modifier,
    imageCapture: ImageCapture,
    videoCapture: VideoCapture<Recorder>?,
    video: Boolean,
    lensFacing: Int,
    onBound: (Camera, CameraCaps) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    AndroidView(factory = { view }, modifier = modifier)

    DisposableEffect(lensFacing, video) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            try {
                val p = future.get(); provider = p
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                p.unbindAll()
                // Photo and video are bound separately: many devices cannot run Preview + ImageCapture + VideoCapture together.
                val cam = if (video && videoCapture != null) p.bindToLifecycle(owner, selector, preview, videoCapture)
                else p.bindToLifecycle(owner, selector, preview, imageCapture)
                val exp = cam.cameraInfo.exposureState
                val caps = CameraCaps(
                    hasFront = p.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA),
                    hasBack = p.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA),
                    evSupported = exp.isExposureCompensationSupported,
                    evRange = exp.exposureCompensationRange.lower..exp.exposureCompensationRange.upper,
                    maxZoom = cam.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f,
                    manual = readManualCaps(cam),
                )
                onBound(cam, caps)
            } catch (e: Exception) {
                onError(e.message ?: "No se pudo abrir la cámara")
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { provider?.unbindAll() }
    }
}

/** Saves a JPEG to Pictures/BXC through MediaStore. Never overwrites existing files. */
fun takePhoto(context: Context, imageCapture: ImageCapture, onSaved: (String?) -> Unit, onError: (String) -> Unit) {
    val name = "BXC_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/BXC")
    }
    val opts = ImageCapture.OutputFileOptions.Builder(context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values).build()
    imageCapture.takePicture(opts, ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
        override fun onImageSaved(output: ImageCapture.OutputFileResults) = onSaved(output.savedUri?.toString())
        override fun onError(exception: ImageCaptureException) = onError(exception.message ?: "Error al guardar")
    })
}

/** Starts a video recording to Movies/BXC. Audio only when the permission was granted. */
@android.annotation.SuppressLint("MissingPermission")
fun startRecording(
    context: Context,
    videoCapture: VideoCapture<Recorder>,
    withAudio: Boolean,
    onFinished: (String?, String?) -> Unit,
): androidx.camera.video.Recording {
    val name = "BXC_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
        if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/BXC")
    }
    val opts = androidx.camera.video.MediaStoreOutputOptions.Builder(context.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        .setContentValues(values).build()
    var pending = videoCapture.output.prepareRecording(context, opts)
    if (withAudio) pending = pending.withAudioEnabled()
    return pending.start(ContextCompat.getMainExecutor(context)) { e ->
        if (e is androidx.camera.video.VideoRecordEvent.Finalize) {
            if (e.hasError() && e.error != androidx.camera.video.VideoRecordEvent.Finalize.ERROR_NONE) onFinished(null, "Error de grabación (${e.error})")
            else onFinished(e.outputResults.outputUri.toString(), null)
        }
    }
}

fun newVideoCapture(): VideoCapture<Recorder> = VideoCapture.withOutput(
    Recorder.Builder()
        .setQualitySelector(
            androidx.camera.video.QualitySelector.from(
                androidx.camera.video.Quality.FHD,
                androidx.camera.video.FallbackStrategy.lowerQualityOrHigherThan(androidx.camera.video.Quality.SD),
            )
        ).build()
)
