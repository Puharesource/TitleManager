package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.animation.animationSources
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.io.path.name
import kotlin.io.path.readText

/** Fingerprint decoded documents and keep one immutable snapshot for deferred animation reads. */
internal class ConfigurationSources {
    private val files = mutableMapOf<String, String>()
    private var animations = emptyMap<String, String>()

    fun read(file: Path, text: String = file.readText()): String {
        files[file.name] = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).toHexString()
        return text
    }

    fun assets(paths: List<Path>, bundled: Map<String, String> = emptyMap()): Map<String, String> {
        val supplied = paths.animationSources()
        animations = if (bundled.isEmpty()) supplied else bundled + supplied
        return animations
    }

    fun sameFile(previous: ConfigurationSources, name: String) = files[name] == previous.files[name]
    fun sameAnimations(previous: ConfigurationSources) = animations == previous.animations
}

/** Compute invalidation once per reload, before visiting connected players. */
internal class ConfigurationChanges(previous: ConfigurationManager?, next: ConfigurationManager) {
    private val before = previous?.advancedConfiguration
    private val after = next.advancedConfiguration
    private val enabled = before?.usingConfig != after.usingConfig
    val bungee = before?.usingBungeeCord != after.usingBungeeCord
    val updates = previous == null || previous.updateTrack != next.updateTrack

    private val files = ConfigurationFiles.acceptedNames.filterTo(mutableSetOf()) {
        previous == null || !next.sources.sameFile(previous.sources, it)
    }

    val changedFonts = (before?.fontFallbacks.orEmpty().keys + after.fontFallbacks.keys).filterTo(mutableSetOf()) {
        before?.fontFallbacks?.get(it) != after.fontFallbacks[it]
    }

    val rendering = enabled || bungee || before?.textFormat != after.textFormat ||
        changedFonts.isNotEmpty() || previous == null || previous.transformationIds != next.transformationIds ||
        !next.sources.sameAnimations(previous.sources) ||
        previous.placeholderConfiguration != next.placeholderConfiguration || ConfigurationFiles.STYLES_CONFIGURATION_FILE_NAME in files ||
        ConfigurationFiles.ICONS_CONFIGURATION_FILE_NAME in files || ConfigurationFiles.GRADIENTS_CONFIGURATION_FILE_NAME in files

    val playerList = rendering || (previous?.global == null) != (next.global == null) || ConfigurationFiles.PLAYER_LIST_CONFIGURATION_FILE_NAME in files
    val sidebar = rendering || next.sidebarFile in files
    val actionbar = rendering || ConfigurationFiles.ACTIONBAR_CONFIGURATION_FILE_NAME in files
    private val timers = enabled || ConfigurationFiles.COUNTDOWNS_CONFIGURATION_FILE_NAME in files
    private val bars = rendering || timers || ConfigurationFiles.BOSS_BARS_CONFIGURATION_FILE_NAME in files ||
        previous?.bossBarsConfiguration?.acceptsRequests != next.bossBarsConfiguration.acceptsRequests

    // Welcome and Announcement entries can inherit named messages and Countdown references.
    val welcome = actionbar || bars || ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME in files ||
        ConfigurationFiles.WELCOME_TITLE_CONFIGURATION_FILE_NAME in files || ConfigurationFiles.WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME in files
    val announcements = actionbar || bars || next.announcementsFile in files

    // Milestones can reference Announcements. Followed Boss bars must bind
    // to the current timer collection after its subscriptions move.
    val countdowns = announcements
    val bossBars = countdowns
}
