package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

class FogRepository(
    private val context: Context,
    private val dao: FogJobDao
) {
    val allJobs: Flow<List<FogJob>> = dao.observeAllJobs()
        .map { list -> list.map { it.toDomain() } }

    suspend fun getJob(id: String): FogJob? = withContext(Dispatchers.IO) {
        dao.getJobById(id)?.toDomain()
    }

    suspend fun saveJob(job: FogJob) = withContext(Dispatchers.IO) {
        dao.upsertJob(job.copy(updatedAtMs = System.currentTimeMillis()).toEntity())
    }

    suspend fun deleteJob(job: FogJob) = withContext(Dispatchers.IO) {
        dao.deleteJobById(job.id)
        cleanupJobFiles(job)
    }

    suspend fun clearFinishedJobs(jobs: List<FogJob>) = withContext(Dispatchers.IO) {
        jobs.filter { it.stage.isTerminal }.forEach { cleanupJobFiles(it) }
        dao.clearCompletedJobs()
    }

    fun getJobWorkDir(jobId: String): File {
        return File(context.cacheDir, "fog_jobs/$jobId").apply { mkdirs() }
    }

    fun writeExportedSrt(jobId: String, outputFileName: String, content: String): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = outputFileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(exportDir, "${jobId.take(8)}_$safeName")
        file.writeText(content, Charsets.UTF_8)
        return file
    }

    fun cleanupJobFiles(job: FogJob) {
        runCatching {
            File(context.cacheDir, "fog_jobs/${job.id}").deleteRecursively()
        }
        job.exportedSrtPath?.let { path ->
            runCatching { File(path).delete() }
        }
    }
}
