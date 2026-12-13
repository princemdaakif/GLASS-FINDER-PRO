package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * WorkManager worker that downloads and verifies an on-device AI model in the background.
 * Continues running even if the Toolkit sheet or app is closed, and automatically resumes
 * partial downloads using HTTP Range requests via [OnDeviceAiModelManager].
 */
class ModelDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val modelId = inputData.getString(KEY_MODEL_ID)
        val model = OnDeviceAiModel.fromId(modelId)
        if (model == null) {
            Log.w(TAG, "Unknown model id in ModelDownloadWorker: $modelId")
            return Result.failure()
        }

        return try {
            val outcome = OnDeviceAiModelManager.ensureModelDownloaded(
                context = applicationContext,
                model = model,
                forceRedownload = false
            )
            if (outcome.isSuccess) {
                Result.success()
            } else {
                // Keep partial .part bytes on disk so user tapping "Retry" resumes cleanly.
                Result.failure()
            }
        } catch (ce: CancellationException) {
            if (OnDeviceAiModelManager.isExplicitlyCancelled(model)) {
                Result.failure()
            } else {
                // OS/process interrupted the worker; WorkManager will reschedule and resume from .part.
                throw ce
            }
        } catch (t: Throwable) {
            Log.w(TAG, "ModelDownloadWorker failed for ${model.id}: ${t.message}")
            Result.failure()
        }
    }

    companion object {
        private const val TAG = "ModelDownloadWorker"
        const val KEY_MODEL_ID = "model_id"
        private const val WORK_PREFIX = "ai_model_download_"

        fun uniqueWorkName(model: OnDeviceAiModel): String = "$WORK_PREFIX${model.id}"

        fun enqueue(context: Context, model: OnDeviceAiModel) {
            val appCtx = context.applicationContext
            val input = Data.Builder()
                .putString(KEY_MODEL_ID, model.id)
                .build()

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
                .setInputData(input)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.SECONDS)
                .addTag(uniqueWorkName(model))
                .build()

            WorkManager.getInstance(appCtx).enqueueUniqueWork(
                uniqueWorkName(model),
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancel(context: Context, model: OnDeviceAiModel) {
            try {
                WorkManager.getInstance(context.applicationContext)
                    .cancelUniqueWork(uniqueWorkName(model))
            } catch (_: Throwable) {
            }
        }
    }
}
