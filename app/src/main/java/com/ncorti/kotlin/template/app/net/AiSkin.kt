package com.ncorti.kotlin.template.app.net

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.ncorti.kotlin.template.app.game.PaletteExtract
import com.ncorti.kotlin.template.app.game.SkinLab
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Optional online skin designer. It asks the free, key-less Pollinations image service to draw a picture
 * for the player's words, then picks the snake's colours from that picture. Only the typed words leave the
 * phone. If the service is busy, slow or offline the caller falls back to the offline [SkinLab].
 */
object AiSkin {
    class Ok(val look: SkinLab.Look, val picture: Bitmap)
    class Fail(val reason: String, val retrySeconds: Int = 0)

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .callTimeout(50, TimeUnit.SECONDS)
        .build()

    internal fun requestUrl(prompt: String, variation: Int): String =
        "https://image.pollinations.ai/prompt".toHttpUrl().newBuilder()
            .addPathSegment("$prompt, colorful snake scales texture, vibrant, simple background")
            .addQueryParameter("width", "256")
            .addQueryParameter("height", "256")
            .addQueryParameter("seed", (1000 + variation * 37).toString())
            .addQueryParameter("safe", "true")
            .build().toString()

    /** Blocking: call from a background thread. Returns [Ok] or [Fail]. */
    fun design(prompt: String, variation: Int): Any {
        val words = prompt.trim().take(40)
        if (words.isEmpty()) return Fail("Type a few words first.")
        return try {
            http.newCall(Request.Builder().url(requestUrl(words, variation)).header("User-Agent", "InfinitySnake").build()).execute().use { resp ->
                if (resp.code == 402 || resp.code == 429) {
                    return Fail("The free AI is busy right now.", resp.header("Retry-After")?.toIntOrNull() ?: 45)
                }
                if (!resp.isSuccessful) return Fail("The AI service answered with error ${resp.code}.")
                val bytes = resp.body?.bytes() ?: return Fail("The AI service sent nothing.")
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return Fail("The AI service did not send a picture.")
                val small = Bitmap.createScaledBitmap(bmp, 64, 64, true)
                val px = IntArray(64 * 64)
                small.getPixels(px, 0, 64, 0, 0, 64, 64)
                val colors = PaletteExtract.fromPixels(px, 64, 64) ?: return Fail("The picture had no clear colours.")
                val base = SkinLab.generate(words, variation)
                Ok(SkinLab.Look(base.name, colors.head, colors.tail, true, false), bmp)
            }
        } catch (e: java.io.IOException) {
            Fail("Could not reach the AI service (no internet or too slow).")
        } catch (e: RuntimeException) {
            Fail("The AI service failed: ${e.javaClass.simpleName}.")
        }
    }
}
