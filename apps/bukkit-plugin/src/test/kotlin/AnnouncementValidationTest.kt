import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createDirectory
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class AnnouncementValidationTest {
    @Test
    fun `automatic bars can stay off while Welcomes and schedules request a named bar`(@TempDir folder: Path) {
        folder.resolve("config.yml").writeText("schemaVersion: 1")
        folder.resolve("boss-bars.yml").writeText("enabled: false\nbars: {notice: {type: timed, text: Hi, duration: 10t}}")
        folder.resolve("welcome.yml").writeText("title: Hello\nbossBar: notice")
        folder.resolve("announcements.yml").writeText(
            "enabled: true\nschedules: {news: {interval: 1h, messages: [{title: Ready, bossBar: notice}]}}",
        )
        val report = validateOffline(folder, mapOf("server-version" to "1.8.8"))
        assertEquals(0, report.exitCode, report.errors.toString())
        assertContains(report.warnings.single { "Boss bars" in it }, "Minecraft 1.8.8 skips Boss bars")
    }

    @Test
    fun `missing schedule references have a semantic diagnostic even before automatic startup`(@TempDir folder: Path) {
        folder.resolve("announcer.yml").writeText("enabled: false\nschedules: {news: {interval: 1s, messages: [gone]}}")
        val finding = validateOffline(folder).diagnostics.single { it.code == "announcement.missing" }
        assertEquals("announcer.yml", finding.location.name)
        assertEquals("schedules.news.messages[0].reference", finding.location.path)
        assertEquals(2, finding.location.line)
    }

    @Test
    fun `only persisted anonymous entries warn about reordering`(@TempDir folder: Path) {
        folder.resolve("announcer.yml").writeText(
            """
            messages: {shop: {title: Offer}}
            schedules:
              news:
                interval: 1h
                persistSelection: true
                messages: [shop, {title: Tip}, {id: extra, title: Tip}]
              other: {interval: 1h, messages: [{title: Tip}]}
            """.trimIndent(),
        )
        val result = validateOffline(folder)
        assertEquals(0, result.exitCode)
        val warning = result.warnings.single { "reorder" in it }
        assertContains(warning, "announcer.yml: schedules.news.messages[1]")
        assertContains(warning, "id")
    }

    @Test
    fun `persisted schedules require an explicit ID for every repeated reference`(@TempDir folder: Path) {
        for (second in listOf("shop", "{reference: shop, id: evening}")) {
            folder.resolve("announcer.yml").writeText(
                """
                messages: {shop: {title: Offer}}
                schedules:
                  news:
                    interval: 1h
                    persistSelection: true
                    messages: [shop, $second]
                """.trimIndent(),
            )
            val error = validateOffline(folder).errors.single()
            assertContains(error, "schedules.news.messages[0]")
            assertContains(error, "shop")
            assertContains(error, "persistSelection")
            assertContains(error, "id")
        }
    }

    @Test
    fun `entry IDs must be unique within a schedule including default reference IDs`(@TempDir folder: Path) {
        for (first in listOf("shop", "{id: shop, title: First}")) {
            folder.resolve("announcer.yml").writeText(
                """
                messages: {shop: {title: Offer}}
                schedules:
                  news:
                    interval: 1h
                    messages: [$first, {id: shop, title: Second}]
                """.trimIndent(),
            )
            val result = validateOffline(folder)
            assertEquals(1, result.exitCode)
            val error = result.errors.single()
            assertContains(error, "announcer.yml")
            assertContains(error, "schedules.news.messages[1]")
            assertContains(error, "shop")
            assertContains(error, "messages[0]")
            assertContains(error, "unique")
        }
    }

    @Test
    fun `only forced alternation warns about ineffective weights`(@TempDir folder: Path) {
        folder.resolve("announcer.yml").writeText(
            """
            enabled: true
            schedules:
              shop:
                interval: 1h
                selection: weighted
                avoidRepeats: true
                messages: [{title: Sale, weight: 2.5}, {title: News}]
              tips:
                interval: 1h
                selection: weighted
                messages: [{title: Home, weight: 2.5}, {title: Map}]
            """.trimIndent(),
        )
        val result = validateOffline(folder)
        assertEquals(0, result.exitCode, result.errors.joinToString())
        val warning = result.warnings.single { "weights" in it }
        assertContains(warning, "announcer.yml: schedules.shop")
        assertContains(warning, "alternate")
        assertContains(warning, "avoidRepeats: false")
    }

    @Test
    fun `weights must be positive finite numbers even in a disabled schedule`(@TempDir folder: Path) {
        for (weight in listOf("0", "-0.1", "NaN", "Infinity", "1e400", "invalid", "null")) {
            folder.resolve("announcer.yml").writeText(
                """
                schedules:
                  news:
                    interval: 1h
                    enabled: false
                    messages: [{title: First}, {title: Second, weight: $weight}]
                """.trimIndent(),
            )
            val report = validateOffline(folder)
            assertEquals(1, report.exitCode, weight)
            assertContains(report.errors.single(), "schedules.news.messages[1]")
            assertContains(report.errors.single(), "weight")
        }
    }

    @Test
    fun `a scheduled bar reports disabled and unsupported delivery without blocking the Title`(@TempDir folder: Path) {
        folder.resolve("announcer.yml").writeText(
            """
            enabled: true
            schedules:
              events:
                interval: 1h
                messages: [{title: Ready, bossBar: {text: Clock, duration: 10t}}]
            """.trimIndent(),
        )
        val disabled = validateOffline(folder)
        assertEquals(0, disabled.exitCode)
        assertContains(disabled.warnings.joinToString(), "announcer.yml")
        assertContains(disabled.warnings.joinToString(), "boss-bars.yml")
        folder.resolve("boss-bars.yml").writeText("enabled: true")
        val legacy = validateOffline(folder, mapOf("server-version" to "1.8.8"))
        assertEquals(0, legacy.exitCode)
        assertContains(legacy.warnings.joinToString(), "Minecraft 1.8.8 skips Boss bars")
    }

    @Test
    fun `invalid inline and overridden frames identify the Announcement source`(@TempDir folder: Path) {
        folder.resolve("boss-bars.yml").writeText("enabled: true\nbars: {notice: {type: controlled, text: Hi}}")
        val file = folder.resolve("announcer.yml")
        val animation = folder.resolve("animations").createDirectory()
        animation.resolve("bad.txt").writeText("[1]green\n[1]orange")
        file.writeText("messages: {event: {bossBar: {reference: notice, color: '\${bad}'}}}")
        val error = validateOffline(folder).errors.single()
        assertContains(error, "announcer.yml: messages.event.bossBar.color")
        assertContains(error, "animations/bad.txt: frame 2")
        file.writeText("messages: {event: {bossBar: {text: Clock, progress: '%{balance|format:missing}'}}}")
        assertContains(validateOffline(folder).errors.single(), "announcer.yml: messages.event.bossBar.progress")
    }

    @Test
    fun `the effective Boss bar validates Countdown lifetimes and names before activation`(@TempDir folder: Path) {
        folder.resolve("countdowns.yml").writeText("countdowns: {event: {duration: 20t}}")
        folder.resolve("boss-bars.yml").writeText(
            """
            bars:
              clock: {text: Clock, type: controlled, progress: {countdown: event, follow: true}}
              sale: {text: Sale, type: timed, duration: 10m}
            """.trimIndent(),
        )
        fun check(fields: String) = run {
            folder.resolve("announcer.yml").writeText(
                """
                messages: {event: {bossBar: clock}}
                schedules:
                  news:
                    interval: 1h
                    messages: [{reference: event, bossBar: {$fields}}]
                """.trimIndent(),
            )
            validateOffline(folder)
        }
        for (fields in listOf(
            "duration: 30s",
            "reference: sale, progress: {countdown: event, follow: true}",
            "progress: {countdown: missing}",
        )) {
            val error = check(fields).errors.single()
            assertContains(error, "announcer.yml")
            assertContains(error, "schedules.news.messages[0].bossBar.progress")
        }
        assertEquals(0, check("progress: remaining, duration: 30s").exitCode)
    }

    @Test
    fun `a reused Actionbar reports invalid text only at its source`(@TempDir folder: Path) {
        folder.resolve("actionbar.yml").writeText("messages: {reward: {text: '%{balance|format:missing}'}}")
        folder.resolve("announcer.yml").writeText(
            """
            messages: {event: {actionbar: {reference: reward}}}
            schedules:
              notices:
                interval: 1m
                messages: [{reference: event, actionbar: {duration: 1s}}]
            """.trimIndent(),
        )
        val error = validateOffline(folder).errors.single()
        assertContains(error, "actionbar.yml")
        assertContains(error, "messages.reward.text")
    }

    @Test
    fun `previewable messages accept all displays and resolve Boss bar definitions offline`(@TempDir folder: Path) {
        folder.resolve("announcer.yml").writeText(
            """
            enabled: false
            textFormat: minimessage
            messages:
              double-xp:
                title: "<yellow>Double XP Weekend!</yellow>"
                subtitle: "<white>Earn twice the experience</white>"
                delay: 1s
                timings: {fadeIn: 500ms, stay: 3s, fadeOut: 1s}
                actionbar: {text: "<gray>Use /event for details</gray>", delay: 5s, duration: 10s}
                bossBar: {reference: double-xp, duration: 30s}
              community:
                title: "<aqua>Join our community!</aqua>"
                chat:
                  - "<gray>Welcome, %{name}!</gray>"
                  - "<aqua>Use /discord to join.</aqua>"
            schedules:
              promotions:
                enabled: true
                initialDelay: 30s
                interval: 5m
                selection: shuffle
                avoidRepeats: true
                messages:
                  - double-xp
                  - community
                  - actionbar: "<gray>Use /help to get started</gray>"
                    bossBar: {text: Help, delay: 1t, duration: 5s, color: green}
              reminders:
                interval: 15m
                messages:
                  - reference: double-xp
                    subtitle: "<white>Only two hours remaining!</white>"
                    actionbar: {duration: 15s}
            """.trimIndent(),
        )
        folder.resolve("boss-bars.yml").writeText("bars: {}")
        val missing = validateOffline(folder).errors.single()
        assertContains(missing, "announcer.yml")
        assertContains(missing, "messages.double-xp.bossBar.reference")
        folder.resolve("boss-bars.yml").writeText("bars: {double-xp: {text: Double XP, color: green}}")
        val report = validateOffline(folder)
        assertEquals(0, report.exitCode, report.errors.joinToString())
    }

    @Test
    fun `personal Countdown references resolve with no schedules or automatic startup`(@TempDir folder: Path) {
        folder.resolve("announcer.yml").writeText("enabled: false\nmessages: {event: {title: Go}}")
        val countdowns = folder.resolve("countdowns.yml")
        fun check(fields: String) = run {
            countdowns.writeText("countdowns: {teleport: {scope: player, duration: 5s, $fields}}")
            validateOffline(folder)
        }
        for ((entry, path) in mapOf(
            "milestones: {2s: missing}" to "milestones.2s.reference",
            "onComplete: {reference: missing}" to "onComplete.reference",
            "onComplete: {title: Hi, weight: 5}" to "onComplete",
            "onCancel: {bossBar: missing}" to "onCancel.bossBar.reference",
            "onComplete: {actionbar: {text: Hi, duration: 0s}}" to "onComplete.actionbar.duration",
        )) {
            val error = check(entry).errors.single()
            assertContains(error, "countdowns.yml")
            assertContains(error, "countdowns.teleport.$path")
        }
        val result = check("milestones: {2s: event}, onComplete: {reference: event, subtitle: Ready}, onCancel: {title: Stop}")
        assertEquals(0, result.exitCode, result.errors.joinToString())
    }

    @Test
    fun `invalid messages and local settings identify their source even when disabled`(@TempDir folder: Path) {
        for ((entry, path) in mapOf(
            "messages: {event: {title: Hi, delay: -1s}}" to "messages.event.delay",
            "messages: {event: {title: Hi, timings: {stay: 999999999t}}}" to "messages.event.timings.stay",
            "messages: {event: {actionbar: {text: Hi, duration: 0s}}}" to "messages.event.actionbar.duration",
            "messages: {event: {actionbar: {reference: absent}}}" to "messages.event.actionbar.reference",
            "schedules: {news: {interval: 1m, messages: [{actionbar: {reference: absent}}]}}" to "schedules.news.messages[0].actionbar.reference",
            "messages: {event: {actionbar: {text: Hi, persistent: true, duration: 1s}}}" to "messages.event.actionbar",
            "messages: {event: {actionbar: {text: Hi, persistent: true, expiration: fade}}}" to "messages.event.actionbar.expiration",
            "messages: {event: {actionbar: {text: Hi, animationMode: loop}}}" to "messages.event.actionbar.animationMode",
            "messages: {event: {bossBar: {text: Hi, duration: 0t}}}" to "messages.event.bossBar.duration",
            "messages: {event: {bossBar: {text: Hi, color: orange}}}" to "messages.event.bossBar.color",
            "schedules: {news: {interval: 0s, messages: [event]}}" to "schedules.news.interval",
            "schedules: {news: {interval: 1m, initialDelay: -1t, messages: [event]}}" to "schedules.news.initialDelay",
            "schedules: {news: {interval: 1m, enabled: false, messages: [missing]}}" to "schedules.news.messages[0].reference",
            "schedules: {news: {interval: 1m, messages: [{title: Hi, timings: {fadeIn: bad}}]}}" to "schedules.news.messages[0].timings.fadeIn",
            "messages: {event: {title: '%{balance|format:missing}'}}" to "messages.event.title",
            "schedules: {news: {interval: 1m, messages: [{actionbar: '%{balance|format:missing}'}]}}" to "schedules.news.messages[0].actionbar.text",
            "schedules: {news: {interval: 1m, defaults: {title: '%{balance|format:missing}'}, messages: [{subtitle: Hi}]}}" to "schedules.news.defaults.title",
            "schedules: {news: {interval: 1m, messages: [{actionbar: {text: Hi, typo: bad}}]}}" to "schedules.news.messages[0].actionbar",
            "messages: {event: {}}" to "messages.event",
        )) {
            folder.resolve("announcer.yml").writeText("enabled: false\n$entry")
            val result = validateOffline(folder)
            assertEquals(1, result.exitCode, entry)
            val error = result.errors.single()
            assertContains(error, "announcer.yml")
            assertContains(error, path)
        }
    }

    @Test
    fun `scheduled Titles and Actionbars need support only for automatic delivery`(@TempDir folder: Path) {
        for (enabled in listOf(true, false)) {
            folder.resolve("announcer.yml").writeText(
                """
                enabled: true
                messages: {event: {title: Event, actionbar: Ready}}
                schedules:
                  promotions:
                    enabled: $enabled
                    interval: 1s
                    messages: [event]
                """.trimIndent(),
            )
            val report = validateOffline(folder, mapOf("actionbar" to "unavailable", "titles" to "unavailable"))
            assertEquals(enabled, report.errors.any { "announcer.yml" in it && "titles" in it })
            assertEquals(enabled, report.errors.any { "announcer.yml" in it && "actionbar" in it })
        }
    }

    @Test
    fun `chat warns once per animated source even in legacy mode or when reused`(@TempDir folder: Path) {
        folder.resolve("animations").createDirectory().resolve("offer.txt").writeText("[2]One\n[2]Two")
        folder.resolve("announcer.yml").writeText(
            """
            textFormat: legacy
            messages:
              news:
                title: '${'$'}{offer}'
                chat:
                  - '${'$'}{offer}'
                  - text: Today
                    hover: '${'$'}{offer}'
                    click: {action: copy_to_clipboard, value: '${'$'}{offer}'}
            schedules:
              greet: {interval: 1h, messages: [news, news]}
            """.trimIndent(),
        )
        val result = validateOffline(folder)
        assertEquals(0, result.exitCode, result.errors.joinToString())
        val warnings = result.warnings.filter { "chat cannot animate in place" in it }
        assertEquals(3, warnings.size, warnings.joinToString())
        for (field in listOf("chat[0]", "chat[1].hover", "chat[1].click.value")) {
            assertContains(warnings.single { field in it }, "announcer.yml: messages.news.")
        }
    }

    @Test
    fun `invalid interactions identify the configured line before a preview`(@TempDir folder: Path) {
        for ((fields, reason) in listOf(
            "click: {action: run_command, value: '/op Bob'}" to "run_command",
            "click: {action: open_url, value: 'file:///local'}" to "http",
            "click: {action: suggest_command, value: ' '}" to "click.value",
            "click: {action: copy_to_clipboard, value: '%{name|format:missing}'}" to "click.value",
            "hover: '%{name|format:missing}'" to "hover",
        )) {
            folder.resolve("announcer.yml").writeText("messages: {help: {chat: [Info, {text: Help, $fields}]}}")
            val error = validateOffline(folder).errors.single()
            assertContains(error, "announcer.yml")
            assertContains(error, "messages.help.chat[1]")
            assertContains(error, reason)
        }
    }
}
