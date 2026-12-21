@file:Suppress("DEPRECATION")

package dev.tarkan.titlemanager.simulation

import io.papermc.paper.scoreboard.numbers.NumberFormat
import net.kyori.adventure.text.Component
import org.bukkit.scoreboard.Criteria
import org.bukkit.scoreboard.DisplaySlot
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.RenderType
import org.bukkit.scoreboard.Score
import org.bukkit.scoreboard.Team
import org.mockbukkit.mockbukkit.scoreboard.ObjectiveMock
import org.mockbukkit.mockbukkit.scoreboard.ScoreMock
import org.mockbukkit.mockbukkit.scoreboard.ScoreboardMock
import org.mockbukkit.mockbukkit.scoreboard.TeamMock

/** Bridge the Bukkit string API to the target server's isolated CraftScoreboard.
 * Only tracked objectives produce packets. Changing boards discards the old
 * display and all its teams, as in CraftScoreboardManager.setPlayerBoard. */
internal class DeliveryScoreboard(private val version: String) : ScoreboardMock() {
    private val listeners = mutableMapOf<SimulatedPlayer, (Int, ByteArray) -> Unit>()
    private val packets = ScoreboardPackets(version) { id, bytes -> listeners.values.forEach { it(id, bytes) } }
    private var displayed: BoardObjective? = null
    private val objectivesByName = mutableMapOf<String, BoardObjective>()
    private val teamsByName = mutableMapOf<String, BoardTeam>()

    fun attach(player: SimulatedPlayer, deliver: (Int, ByteArray) -> Unit) {
        check(displayed == null && teamsByName.isEmpty()) { "Only fresh sidebars can be assigned" }
        listeners[player] = deliver
    }

    fun detach(player: SimulatedPlayer) {
        displayed?.let { packets.objective(it.name, 1) }
        teamsByName.keys.forEach { packets.team(it, 1) }
        listeners.remove(player)
    }

    override fun getObjective(name: String): ObjectiveMock? = objectivesByName[name]
    override fun getObjectives(): Set<Objective> = objectivesByName.values.toSet()

    override fun registerNewObjective(name: String, criteria: String): ObjectiveMock =
        registerNewObjective(name, criteria, name)

    override fun registerNewObjective(name: String, criteria: String, displayName: String): ObjectiveMock {
        require(criteria == "dummy")
        packets.createObjective(name, displayName)
        return BoardObjective(name, displayName).also { objectivesByName[name] = it }
    }

    override fun registerNewObjective(name: String, criteria: Criteria, displayName: String): ObjectiveMock {
        if (version == "1.17.1") throw NoClassDefFoundError("org/bukkit/scoreboard/Criteria")
        require(criteria == Criteria.DUMMY)
        return registerNewObjective(name, "dummy", displayName)
    }

    private inner class BoardObjective(name: String, title: String) :
        ObjectiveMock(this@DeliveryScoreboard, name, Component.text(title), Criteria.DUMMY, RenderType.INTEGER) {
        val entries = mutableMapOf<String, ScoreMock>()

        override fun displayName(displayName: Component?) {
            packets.component(name, requireNotNull(displayName), heading = true)
            if (displayed === this) packets.objective(name, 2)
        }

        override fun setDisplayName(title: String) {
            packets.title(name, title)
            if (displayed === this) packets.objective(name, 2)
        }

        override fun setDisplaySlot(slot: DisplaySlot?) {
            require(slot == DisplaySlot.SIDEBAR)
            displayed = this
            packets.objective(name, 0)
            packets.display(name)
        }

        override fun getScore(entry: String): ScoreMock = entries.getOrPut(entry) {
            object : ScoreMock(this, entry) {
                private var previous: Int? = null
                private var currentFormat: NumberFormat? = null

                override fun numberFormat(): NumberFormat? {
                    if (!packets.scoreFormats) throw NoSuchMethodError("Score.numberFormat")
                    return currentFormat
                }

                override fun numberFormat(format: NumberFormat?) {
                    if (!packets.scoreFormats) throw NoSuchMethodError("Score.numberFormat")
                    currentFormat = format
                    packets.score(name, entry, previous ?: 0, previous == null, format)
                    previous = previous ?: 0
                }

                override fun setScore(value: Int) {
                    if (value == previous) return
                    packets.score(name, entry, value, previous == null, currentFormat)
                    previous = value
                }
            }
        }

        override fun unregister() {
            if (displayed === this) {
                packets.objective(name, 1)
                displayed = null
            }
            packets.unregisterObjective(name)
            objectivesByName.remove(name)
        }
    }

    override fun resetScores(entry: String) {
        if (displayed?.entries?.remove(entry) != null) packets.reset(entry)
    }

    override fun getTeam(name: String): Team? = teamsByName[name]

    override fun registerNewTeam(name: String): Team {
        packets.createTeam(name)
        return BoardTeam(name).also { teamsByName[name] = it }
    }

    private inner class BoardTeam(name: String) : TeamMock(name, this@DeliveryScoreboard) {
        override fun prefix(prefix: Component?) = packets.component(name, requireNotNull(prefix), heading = false)
        override fun setPrefix(prefix: String) = packets.modifyTeam(name, "setPrefix", prefix)
        override fun setSuffix(suffix: String) = packets.modifyTeam(name, "setSuffix", suffix)
        override fun addEntry(entry: String) = packets.member(name, entry)
        override fun unregister() {
            packets.team(name, 1)
            packets.unregisterTeam(name)
            teamsByName.remove(name)
        }
    }
}
