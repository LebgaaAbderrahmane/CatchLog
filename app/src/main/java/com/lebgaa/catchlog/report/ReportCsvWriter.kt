package com.lebgaa.catchlog.report

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream

/**
 * Writes UTF-8 CSV bytes to a caller-supplied stream (SAF content URI output stream).
 * Returns false for null/unavailable/failing streams so the UI never reports false success.
 */
object ReportCsvWriter {
    suspend fun write(
        csv: String,
        openOutput: () -> OutputStream?,
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val stream = openOutput() ?: return@withContext false
            stream.use { it.write(csv.toByteArray(Charsets.UTF_8)); it.flush() }
            true
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            false
        }
    }
}
