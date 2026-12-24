package orrery.app.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.IOException

private const val RELEASES = "https://github.com/xDeZex/ti/releases"

/** Where somebody who has no Orrery yet downloads it. */
const val LATEST_RELEASE_PAGE = "$RELEASES/latest"

/** Describes the newest release; GitHub redirects it to that release's file. */
const val LATEST_RELEASE_URL = "$RELEASES/latest/download/update.json"

private val json = Json { ignoreUnknownKeys = true }
private val apkName = Regex("[A-Za-z0-9._-]+\\.apk")
private val sha256Hex = Regex("[0-9a-fA-F]{64}")

/** A published version, as its `update.json` describes it. */
@Serializable
data class Release(
    val versionCode: Int,
    val versionName: String,
    val apk: String,
    val sha256: String,
    val size: Long,
    val notes: String = "",
) {
    init {
        require(versionCode > 0) { "versionCode $versionCode" }
        require(apkName.matches(apk)) { "apk $apk" }
        require(sha256Hex.matches(sha256)) { "sha256 $sha256" }
        require(size > 0) { "size $size" }
    }

    /** By tag and not `latest`, which may have moved on since the check. */
    val apkUrl: String get() = "$RELEASES/download/v$versionCode/$apk"

    companion object {
        /** @throws IOException when [text] does not describe a release */
        fun parse(text: String): Release = try {
            json.decodeFromString(text)
        } catch (e: IllegalArgumentException) { // SerializationException is one too
            throw IOException("the release description is unreadable", e)
        }
    }
}
