package io.github.amahteru.locationspoofer.viewmodel

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.amahteru.locationspoofer.data.repository.SettingsRepository
import io.github.amahteru.locationspoofer.ui.BuildConfig
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
import io.github.amahteru.locationspoofer.utils.UpdateManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

data class LatestBuild(
    val sha: String,
    val runId: Long,
    val runUrl: String,
    val createdAt: String,
    val compareStatus: String,
) {
    val shortSha: String
        get() = sha.take(7)

    val hasUpdate: Boolean
        get() = compareStatus == "ahead" || compareStatus == "diverged"

    val isUncomparable: Boolean
        get() = compareStatus == "unknown"
}

data class UpdateUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val latestBuild: LatestBuild? = null,
    val hasGithubToken: Boolean = false,
    val isResolvingDownload: Boolean = false,
    val activeDownloadId: Long? = null,
    val downloadProgress: Int = 0,
    val downloadStatus: Int = DownloadManager.STATUS_PENDING,
)

@Serializable
private data class WorkflowRunsResponse(
    @SerialName("workflow_runs") val workflowRuns: List<WorkflowRun> = emptyList()
)

@Serializable
private data class WorkflowRun(
    val id: Long,
    @SerialName("head_sha") val headSha: String,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable private data class CompareResponse(val status: String = "unknown")

@Serializable
private data class ArtifactsResponse(val artifacts: List<WorkflowArtifact> = emptyList())

@Serializable
private data class WorkflowArtifact(
    val id: Long = -1L,
    val name: String = "",
    val expired: Boolean = false,
    @SerialName("archive_download_url") val archiveDownloadUrl: String = "",
)

class UpdateViewModel(
    application: Application,
    private val settingsRepository: SettingsRepository,
) : AndroidViewModel(application) {
    private val context: Context
        get() = getApplication()

    private val mutableUiState =
        MutableStateFlow(
            UpdateUiState(hasGithubToken = settingsRepository.githubToken.isNotBlank())
        )
    val uiState: StateFlow<UpdateUiState> = mutableUiState.asStateFlow()

    private val updateManager = UpdateManager(context)
    private val okHttpClient = OkHttpClient()
    private val noRedirectClient = okHttpClient.newBuilder().followRedirects(false).build()
    private val apiJson = Json { ignoreUnknownKeys = true }

    val githubToken: String
        get() = settingsRepository.githubToken

    fun fetchLatestBuild() {
        mutableUiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val build = loadLatestBuild()
                withContext(Dispatchers.Main) {
                    mutableUiState.update { it.copy(isLoading = false, latestBuild = build) }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    mutableUiState.update { it.copy(isLoading = false, error = e.message) }
                }
            }
        }
    }

    private fun loadLatestBuild(): LatestBuild {
        val runs =
            getJson(
                "$API/actions/workflows/$WORKFLOW/runs?branch=main&event=push&status=success&per_page=1"
            ) ?: throw Exception("Failed to fetch builds")
        val run =
            apiJson.decodeFromString<WorkflowRunsResponse>(runs).workflowRuns.firstOrNull()
                ?: throw Exception("No successful build")
        val headSha = run.headSha

        val compareStatus =
            if (headSha == BuildConfig.COMMIT_SHA) {
                "identical"
            } else {
                getJson("$API/compare/${BuildConfig.COMMIT_SHA}...$headSha?per_page=1")?.let {
                    apiJson.decodeFromString<CompareResponse>(it).status
                } ?: "unknown"
            }

        return LatestBuild(
            sha = headSha,
            runId = run.id,
            runUrl = run.htmlUrl,
            createdAt = run.createdAt,
            compareStatus = compareStatus,
        )
    }

    private fun findArtifact(runId: Long): WorkflowArtifact? {
        val body = getJson("$API/actions/runs/$runId/artifacts") ?: return null
        return apiJson.decodeFromString<ArtifactsResponse>(body).artifacts.firstOrNull {
            !it.expired && it.name.endsWith(".apk") && !it.name.contains("unsigned")
        }
    }

    private fun getJson(url: String): String? {
        val request =
            Request.Builder().url(url).header("Accept", "application/vnd.github+json").build()
        okHttpClient.newCall(request).execute().use { response ->
            if (response.code == 404) return null
            if (!response.isSuccessful) throw Exception("GitHub API ${response.code}")
            return response.body.string()
        }
    }

    fun saveGithubToken(token: String) {
        val trimmed = token.trim()
        settingsRepository.githubToken = trimmed
        mutableUiState.update { it.copy(hasGithubToken = trimmed.isNotEmpty()) }
    }

    fun getIgnoredSha(): String = settingsRepository.getIgnoredVersion()

    fun ignoreBuild(sha: String) {
        settingsRepository.setIgnoredVersion(sha)
    }

    fun startUpdate() {
        val state = mutableUiState.value
        val build = state.latestBuild ?: return
        if (state.isResolvingDownload) return
        val token = settingsRepository.githubToken

        mutableUiState.update { it.copy(isResolvingDownload = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val artifact = runCatching { findArtifact(build.runId) }.getOrNull()
            val browserUrl =
                artifact
                    ?.id
                    ?.takeIf { it > 0L }
                    ?.let { "${build.runUrl.trimEnd('/')}/artifacts/$it" } ?: build.runUrl
            val downloadUrl =
                if (token.isNotBlank()) {
                    artifact?.let {
                        runCatching { resolveArtifactUrl(it.archiveDownloadUrl, token) }.getOrNull()
                    }
                } else {
                    null
                }
            withContext(Dispatchers.Main) {
                mutableUiState.update { it.copy(isResolvingDownload = false) }
                if (artifact != null && downloadUrl != null) {
                    startDownload(downloadUrl, artifact.name)
                } else {
                    if (token.isNotBlank()) {
                        AppSnackbar.show(
                            context.getString(R.string.github_token_download_failed),
                            long = true,
                        )
                    }
                    openInBrowser(browserUrl)
                }
            }
        }
    }

    private fun resolveArtifactUrl(artifactUrl: String, token: String): String? {
        val request =
            Request.Builder()
                .url(artifactUrl)
                .header("Accept", "application/vnd.github+json")
                .header("Authorization", "Bearer $token")
                .build()
        noRedirectClient.newCall(request).execute().use { response ->
            return if (response.isRedirect) response.header("Location") else null
        }
    }

    private fun openInBrowser(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    private fun startDownload(url: String, fileName: String) {
        val downloadId = updateManager.downloadApk(url, fileName)
        mutableUiState.update {
            it.copy(
                activeDownloadId = downloadId,
                downloadProgress = 0,
                downloadStatus = DownloadManager.STATUS_PENDING,
            )
        }
        monitorDownload(downloadId)
    }

    private fun monitorDownload(downloadId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                val status = updateManager.getDownloadStatus(downloadId)
                val progress = updateManager.getDownloadProgress(downloadId)

                withContext(Dispatchers.Main) {
                    mutableUiState.update {
                        it.copy(
                            downloadStatus = status,
                            downloadProgress = progress,
                        )
                    }
                }

                if (
                    status == DownloadManager.STATUS_SUCCESSFUL ||
                        status == DownloadManager.STATUS_FAILED
                ) {
                    break
                }
                delay(500)
            }
        }
    }

    fun installApk() {
        mutableUiState.value.activeDownloadId?.let { downloadId ->
            updateManager.installApk(downloadId)
        }
    }

    fun cancelDownload() {
        mutableUiState.value.activeDownloadId?.let { downloadId ->
            updateManager.cancelDownload(downloadId)
            mutableUiState.update {
                it.copy(
                    activeDownloadId = null,
                    downloadProgress = 0,
                    downloadStatus = DownloadManager.STATUS_PENDING,
                )
            }
        }
    }

    private companion object {
        const val API = "https://api.github.com/repos/amahteru/location-spoofer"
        const val WORKFLOW = "build.yml"
    }
}
