package com.butcem.app.ocr

import android.content.Context
import android.net.Uri
import com.butcem.app.data.OcrLine
import com.butcem.app.data.ReceiptParser
import com.butcem.app.data.ReceiptResult
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Fiş fotoğrafını telefonda okur (Google ML Kit, model uygulamanın içinde).
 * İnternet gerekmez, fotoğraf hiçbir yere gönderilmez.
 */
object ReceiptScanner {

    suspend fun scan(context: Context, uri: Uri): ReceiptResult {
        val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, uri) }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val text = suspendCancellableCoroutine<Text> { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
            val lines = text.textBlocks.flatMap { it.lines }.mapNotNull { l ->
                l.boundingBox?.let { r -> OcrLine(l.text, r.left, r.top, r.right, r.bottom) }
            }
            return withContext(Dispatchers.Default) { ReceiptParser.parse(lines) }
        } finally {
            recognizer.close()
        }
    }
}
