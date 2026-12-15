package com.razdeli.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ResponseFormat
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.razdeli.domain.money.MoneyMath
import com.razdeli.domain.ocr.FnsQrData
import com.razdeli.domain.ocr.ParsedReceipt
import com.razdeli.domain.ocr.VlmReceiptJsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

sealed interface VlmRunResult {
    data class Success(
        val parsed: ParsedReceipt,
        val backendLabel: String,
        val elapsedMs: Long,
    ) : VlmRunResult

    data class Error(val message: String) : VlmRunResult
}

/**
 * Локальный мультимодальный движок разбора чеков на базе Google LiteRT-LM (Gemma 4 E2B).
 * Работает полностью на устройстве без интернета и без бэкенда.
 *
 * Подаёт в модель само фото чека + подсказку от PaddleOCR + контрольную сумму из QR ФНС:
 * Vision видит вёрстку, переносы и нормальные русские названия, а OCR-подсказка страхует мелкие копейки.
 */
class LocalVlmReceiptEngine(private val context: Context) {

    private val mutex = Mutex()
    private var engine: Engine? = null
    private var loadedModelPath: String? = null
    private var loadedBackendLabel: String = "GPU"

    suspend fun parseReceipt(
        modelPath: String,
        bitmap: Bitmap,
        qrData: FnsQrData?,
        rawOcrLines: List<String>,
        onProgress: (String) -> Unit = {},
    ): VlmRunResult = withContext(Dispatchers.Default) {
        val started = System.currentTimeMillis()
        mutex.withLock {
            try {
                onProgress("Загружаю локальную Gemma 4 в память…")
                val activeEngine = ensureEngineLoaded(modelPath)

                onProgress("Gemma 4 изучает фото чека…")
                val jpegBytes = encodeBitmapForVlm(bitmap, maxSide = 1024)
                val userPrompt = buildPrompt(qrData, rawOcrLines)

                val rawOutput = runConversation(activeEngine, jpegBytes, userPrompt, useJsonSchema = true)
                    ?: runConversation(activeEngine, jpegBytes, userPrompt, useJsonSchema = false)
                    ?: return@withContext VlmRunResult.Error("Модель вернула пустой ответ")

                Log.d(TAG, "Raw Gemma 4 receipt JSON: $rawOutput")
                val parsed = VlmReceiptJsonParser.parse(rawOutput, qrData, rawOcrLines)
                    ?: return@withContext VlmRunResult.Error("Не удалось разобрать JSON ответа модели")

                VlmRunResult.Success(
                    parsed = parsed,
                    backendLabel = loadedBackendLabel,
                    elapsedMs = System.currentTimeMillis() - started,
                )
            } catch (t: Throwable) {
                Log.e(TAG, "Local VLM failed", t)
                VlmRunResult.Error(t.message ?: t::class.java.simpleName)
            }
        }
    }

    fun close() {
        runCatching { engine?.close() }
        engine = null
        loadedModelPath = null
    }

    private fun ensureEngineLoaded(modelPath: String): Engine {
        val existing = engine
        if (existing != null && loadedModelPath == modelPath && existing.isInitialized()) {
            return existing
        }
        close()

        val cacheDir = File(context.cacheDir, "litertlm_cache").apply { mkdirs() }.absolutePath
        // Сначала пробуем GPU (быстро на Snapdragon/Adreno), при неудаче откатываемся на CPU
        val gpuAttempt = runCatching {
            val cfg = EngineConfig(
                modelPath = modelPath,
                backend = Backend.GPU(),
                visionBackend = Backend.GPU(),
                maxNumTokens = 4096,
                maxNumImages = 1,
                cacheDir = cacheDir,
            )
            Engine(cfg).also { it.initialize() }
        }
        val created = gpuAttempt.getOrElse { gpuErr ->
            Log.w(TAG, "GPU backend unavailable (${gpuErr.message}), falling back to CPU")
            val cpuCfg = EngineConfig(
                modelPath = modelPath,
                backend = Backend.CPU(),
                visionBackend = Backend.CPU(),
                maxNumTokens = 4096,
                maxNumImages = 1,
                cacheDir = cacheDir,
            )
            loadedBackendLabel = "CPU"
            Engine(cpuCfg).also { it.initialize() }
        }
        if (gpuAttempt.isSuccess) {
            loadedBackendLabel = "GPU"
        }
        engine = created
        loadedModelPath = modelPath
        return created
    }

    private fun runConversation(
        activeEngine: Engine,
        jpegBytes: ByteArray,
        userPrompt: String,
        useJsonSchema: Boolean,
    ): String? = runCatching {
        val convConfig = ConversationConfig(
            systemInstruction = Contents.of(SYSTEM_PROMPT),
            samplerConfig = SamplerConfig(
                topK = 20,
                topP = 0.9,
                temperature = 0.05,
                seed = 42,
            ),
            thinkingConfig = ThinkingConfig(enableThinking = false),
            enableResponseFormat = useJsonSchema,
        )
        activeEngine.createConversation(convConfig).use { conversation ->
            val input = Contents.of(
                Content.ImageBytes(jpegBytes),
                Content.Text(userPrompt),
            )
            val response = if (useJsonSchema) {
                conversation.sendMessage(
                    contents = input,
                    responseFormat = ResponseFormat.json(VlmReceiptJsonParser.RECEIPT_JSON_SCHEMA),
                )
            } else {
                conversation.sendMessage(contents = input)
            }
            response.contents.contents
                .filterIsInstance<Content.Text>()
                .joinToString("") { it.text }
                .trim()
                .takeIf { it.isNotEmpty() }
        }
    }.onFailure { err ->
        Log.w(TAG, "Conversation attempt (schema=$useJsonSchema) failed: ${err.message}")
    }.getOrNull()

    private fun encodeBitmapForVlm(bitmap: Bitmap, maxSide: Int): ByteArray {
        val side = max(bitmap.width, bitmap.height)
        val scaled = if (side > maxSide) {
            val scale = maxSide.toFloat() / side.toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                true,
            )
        } else {
            bitmap
        }
        return try {
            ByteArrayOutputStream().use { bos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 90, bos)
                bos.toByteArray()
            }
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    private fun buildPrompt(qrData: FnsQrData?, rawOcrLines: List<String>): String = buildString {
        appendLine("Разбери этот чек в JSON строго по схеме:")
        appendLine("""{"merchant":"Название заведения","items":[{"name":"Название позиции","qty":1,"total":123.45}],"adjustments":[{"name":"Доставка или скидка","kind":"DELIVERY|SERVICE_FEE|TIP|DISCOUNT","amount":0}],"total":123.45}""")
        appendLine("Правила:")
        appendLine("1. В items включай только купленные блюда/товары. Убирай НДС (НДС 10%, НДС 22%), формулы вроде 2*141.98 и знаки = из названия.")
        appendLine("2. Исправляй опечатки термопринтера на нормальный русский язык, объединяй перенесённые на вторую строку названия.")
        appendLine("3. В поле total каждой позиции ставь ИТОГОВУЮ сумму строки (с копейками, точка как разделитель), а не цену за единицу.")
        appendLine("4. В поле qty ВСЕГДА ставь точное количество купленных штук из формулы или колонки количества (например, из 2*141.98 = 283.96 или ×2 ставь qty=2, total=283.96; не путай с размером порции в названии вроде «3 шт Стрипсы 2*141.98», где qty=2).")
        appendLine("5. НЕ включай в items строки ИТОГ, СУММА НДС, БЕЗНАЛИЧНЫЙ, номер заказа, телефон, ИНН, рекламу.")
        appendLine("6. В merchant пиши понятное название заведения/магазина (например, Ресторан Европа Сити или Rostic's), а не ООО, если на чеке есть бренд.")
        if (qrData != null) {
            appendLine("7. Точный итог чека из QR ФНС: ${MoneyMath.formatRubles(qrData.totalMinor)}. Сумма всех items + adjustments должна сойтись с ним до копейки.")
        }
        if (rawOcrLines.isNotEmpty()) {
            appendLine()
            appendLine("Подсказка быстрого OCR (возможны опечатки в буквах, всегда проверяй по фото):")
            rawOcrLines.take(55).forEach { line ->
                appendLine(line)
            }
        }
    }

    companion object {
        private const val TAG = "LocalVlmReceipt"

        private const val SYSTEM_PROMPT =
            "Ты точный парсер российских кассовых чеков и скриншотов доставок. Отвечай строго одним валидным JSON-объектом без markdown и без пояснений."
    }
}
