package com.akash.agni.ui.form

import android.view.OrientationEventListener
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.akash.agni.form.FailureRun
import com.akash.agni.form.BodyFrame
import com.akash.agni.form.Joints
import com.akash.agni.form.Pt
import com.akash.agni.form.rotationFor
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation

/**
 * The only code that touches the camera and the pose detector: it shows the preview and hands on the 33
 * body points of each frame. Pictures are read in memory and dropped; nothing is written or sent. The
 * camera is released when this leaves the screen.
 */
@Composable
fun FormCamera(
    front: Boolean,
    onFrame: (BodyFrame, turn: Int) -> Unit,
    onError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val frame by rememberUpdatedState(onFrame)
    val failed by rememberUpdatedState(onError)
    AndroidView({ view }, modifier)

    LaunchedEffect(front, owner) {
        val executor = Executors.newSingleThreadExecutor()
        var detector: PoseDetector? = null
        var provider: ProcessCameraProvider? = null
        var state: LiveData<CameraState>? = null
        // Another app that holds the camera reports itself here, not as an exception.
        val watch = Observer<CameraState> { if (it.error != null) failed() }
        val failures = FailureRun()
        val preview: Preview
        val analysis: ImageAnalysis
        // 4:3 for both, so that the points and the picture show the same crop.
        val shape = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()
        preview = Preview.Builder().setResolutionSelector(shape).build()
        analysis = ImageAnalysis.Builder().setResolutionSelector(shape)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        // Gravity decides which way is up, also when the screen does not turn with the phone.
        val orientation = object : OrientationEventListener(context) {
            override fun onOrientationChanged(degrees: Int) {
                if (degrees != ORIENTATION_UNKNOWN) analysis.targetRotation = rotationFor(degrees)
            }
        }
        try {
            val found = PoseDetection.getClient(
                PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build(),
            )
            detector = found
            val cameras = ProcessCameraProvider.awaitInstance(context)
            provider = cameras
            val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            preview.setSurfaceProvider(view.surfaceProvider)
            val camera = cameras.bindToLifecycle(owner, selector, preview, analysis)
            state = camera.cameraInfo.cameraState.also { it.observe(owner, watch) }
            analysis.setAnalyzer(executor) { proxy ->
                val screen = view.display?.rotation ?: Surface.ROTATION_0
                val turn = camera.cameraInfo.getSensorRotationDegrees(screen) - proxy.imageInfo.rotationDegrees
                val body = read(proxy, found)
                if (failures.add(body != null)) failed()
                if (body != null) frame(body, (turn + 360) % 360)
            }
            orientation.enable()
            awaitCancellation()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed()
        } finally {
            orientation.disable()
            state?.removeObserver(watch)
            analysis.clearAnalyzer()
            provider?.unbind(preview, analysis)
            val closing = detector
            // On the camera thread, after the frame that may still be in work.
            executor.execute { closing?.close() }
            executor.shutdown()
        }
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
private fun read(proxy: ImageProxy, detector: PoseDetector): BodyFrame? = try {
    proxy.image?.let { image ->
        val turn = proxy.imageInfo.rotationDegrees
        val width = if (turn % 180 == 0) proxy.width else proxy.height
        val height = if (turn % 180 == 0) proxy.height else proxy.width
        val pose = Tasks.await(detector.process(InputImage.fromMediaImage(image, turn)))
        bodyFrame(pose, proxy.imageInfo.timestamp / 1_000_000, width.toFloat(), height.toFloat())
    }
} catch (e: Exception) {
    null // One unreadable frame is not worth stopping for; many in a row are, see FailureRun.
} finally {
    proxy.close()
}

private fun bodyFrame(pose: Pose, timeMs: Long, width: Float, height: Float): BodyFrame {
    val marks = pose.allPoseLandmarks.sortedBy { it.landmarkType }
    val points = if (marks.size < Joints.COUNT) emptyList() else marks.map {
        Pt(it.position.x / height, it.position.y / height, it.inFrameLikelihood)
    }
    return BodyFrame(timeMs, points, width / height)
}
