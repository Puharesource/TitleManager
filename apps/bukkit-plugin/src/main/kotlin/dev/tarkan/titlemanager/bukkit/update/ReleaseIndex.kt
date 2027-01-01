package dev.tarkan.titlemanager.bukkit.update

import dev.tarkan.titlemanager.bukkit.configuration.ReleaseTrack
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException

@Serializable
private class Release(val version: String, val track: ReleaseTrack, val sequence: Long? = null)

internal class UpdateResult(val version: String, val available: Boolean)

private val index = Json { ignoreUnknownKeys = true }

internal fun latestRelease(json: String, track: ReleaseTrack, installed: String, sequence: Long?): UpdateResult? {
    val current = SemanticVersion.parse(installed) ?: return null
    // The shared index is already in descending version and build order.
    val releases = try {
        index.decodeFromString<List<Release>>(json)
    } catch (failure: SerializationException) {
        throw IOException("Invalid release index", failure)
    }
    for (release in releases) {
        if (release.track > track || '+' in release.version) continue
        val version = SemanticVersion.parse(release.version) ?: continue
        if (version.track != release.track) continue
        if (release.track != ReleaseTrack.SNAPSHOT) return UpdateResult(release.version, version > current)

        val build = release.sequence?.takeIf { it > 0 } ?: continue
        val newer = isNewerBuild(version.compareTo(current), sequence, build)
        return UpdateResult("${release.version}+$build", newer)
    }
    return null
}

private fun isNewerBuild(comparison: Int, installed: Long?, build: Long) =
    comparison > 0 || (comparison == 0 && installed != null && installed > 0 && build > installed)

internal class SemanticVersion private constructor(
    private val major: Long,
    private val minor: Long,
    private val patch: Long,
    val track: ReleaseTrack,
    private val ordinal: Long?,
) : Comparable<SemanticVersion> {
    override fun compareTo(other: SemanticVersion): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch }, { -it.track.ordinal }, { it.ordinal })

    companion object {
        private const val NUMBER = "(0|[1-9][0-9]*)"
        private val pattern = Regex("""[vV]?$NUMBER\.$NUMBER\.$NUMBER(?:-(?:(alpha|beta)(?:\.$NUMBER)?|(SNAPSHOT)))?""")

        fun parse(value: String): SemanticVersion? {
            val match = pattern.matchEntire(value.trim().substringBefore('+')) ?: return null
            val (major, minor, patch, preview, ordinal, snapshot) = match.destructured
            val track = when {
                preview == "alpha" -> ReleaseTrack.ALPHA
                preview == "beta" -> ReleaseTrack.BETA
                snapshot.isNotEmpty() -> ReleaseTrack.SNAPSHOT
                else -> ReleaseTrack.STABLE
            }
            return SemanticVersion(
                major.toLongOrNull() ?: return null,
                minor.toLongOrNull() ?: return null,
                patch.toLongOrNull() ?: return null,
                track,
                if (ordinal.isEmpty()) null else ordinal.toLongOrNull() ?: return null,
            )
        }
    }
}
