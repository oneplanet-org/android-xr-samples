package com.example.oneplanetandroidxrsample261225localimagellm

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageProxy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** 2D表示と空間表示を切り替えても、状態とモデルを保持する。 */
class DescribeViewModel(application: Application) : AndroidViewModel(application) {

    var answer by mutableStateOf("ボタンを押すと、写っているものを説明します。")
        private set
    var busy by mutableStateOf(false)
        private set

    /** ボタンを押した直後に撮った画像。 */
    var photo by mutableStateOf<Bitmap?>(null)
        private set

    /** ボタンを押した時刻。考え中のカウント表示に使う。 */
    var startedAt = 0L
        private set

    private val wantCapture = AtomicBoolean(false)
    private val gemmaExecutor = Executors.newSingleThreadExecutor()
    private val describer = GemmaDescriber(application)

    val cameraExecutor = Executors.newSingleThreadExecutor()

    fun requestDescribe() {
        if (busy) return
        busy = true
        answer = "考えています..."
        photo = null
        startedAt = SystemClock.elapsedRealtime()
        wantCapture.set(true)
    }

    fun showError(message: String) {
        wantCapture.set(false)
        answer = message
        busy = false
    }

    /** cameraExecutor から呼ばれる。 */
    fun analyze(image: ImageProxy) {
        try {
            if (!wantCapture.compareAndSet(true, false)) return
            val bitmap = image.toBitmap()
            val rotation = image.imageInfo.rotationDegrees

            val shown = Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height,
                Matrix().apply { postRotate(rotation.toFloat()) }, true
            )
            getApplication<Application>().mainExecutor.execute { photo = shown }

            gemmaExecutor.execute {
                val text = try {
                    val result = describer.describe(bitmap, rotation)
                    val total = SystemClock.elapsedRealtime() - startedAt
                    // モデルが入れた改行を取り除く
                    val oneLine = result.replace(Regex("\\s*\\n\\s*"), "").trim()
                    "$oneLine\n（${formatSeconds(total)}）"
                } catch (e: Throwable) {
                    Log.e(TAG, "Describe failed", e)
                    "失敗しました: ${e.message ?: e.javaClass.simpleName}"
                }
                getApplication<Application>().mainExecutor.execute {
                    answer = text
                    busy = false
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Capture failed", e)
            getApplication<Application>().mainExecutor.execute {
                showError("撮影に失敗しました: ${e.message}")
            }
        } finally {
            image.close()
        }
    }

    override fun onCleared() {
        gemmaExecutor.execute { describer.close() }
        gemmaExecutor.shutdown()
        cameraExecutor.shutdown()
    }

    private companion object {
        const val TAG = "ImageLLM"
    }
}

fun formatSeconds(millis: Long): String = "%d.%03d秒".format(millis / 1000, millis % 1000)