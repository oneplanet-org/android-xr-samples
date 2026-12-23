package com.example.oneplanetandroidxrsample261225localimagellm

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import java.io.ByteArrayOutputStream
import java.io.File

/** すべて同じバックグラウンドスレッドから呼ぶこと。 */
class GemmaDescriber(private val context: Context) : AutoCloseable {

    private var engine: Engine? = null

    private fun loadEngine(): Engine {
        engine?.let { return it }

        val model = File(context.getExternalFilesDir(null), MODEL_NAME)
        require(model.exists()) { "モデルがありません: ${model.absolutePath}" }

        val created = Engine(
            EngineConfig(
                modelPath = model.absolutePath,
                backend = Backend.CPU(),
                visionBackend = Backend.GPU(),
                cacheDir = context.cacheDir.path
            )
        )
        try {
            created.initialize()
        } catch (e: Exception) {
            created.close()
            throw e
        }
        engine = created
        return created
    }

    fun describe(source: Bitmap, rotationDegrees: Int): String {
        val scale = minOf(1f, 128f / maxOf(source.width, source.height))
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotationDegrees.toFloat())
        }
        val bitmap = Bitmap.createBitmap(
            source, 0, 0, source.width, source.height, matrix, true
        )
        val jpeg = ByteArrayOutputStream().also {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)
        }.toByteArray()

        return loadEngine().createConversation().use { conversation ->
            conversation.sendMessage(
                Contents.of(
                    Content.ImageBytes(jpeg),
                    Content.Text("画像の主な物の名前と特徴を短い1文で答えろ")
                )
            ).toString()
        }
    }

    override fun close() {
        engine?.close()
        engine = null
    }

    companion object {
        const val MODEL_NAME = "gemma-3n-E2B-it-int4.litertlm"
    }
}