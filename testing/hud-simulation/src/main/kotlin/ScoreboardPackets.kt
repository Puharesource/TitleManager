package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.TeamEncoding
import dev.tarkan.titlemanager.hud.paperProtocols
import io.papermc.paper.scoreboard.numbers.FixedFormat
import io.papermc.paper.scoreboard.numbers.NumberFormat
import io.papermc.paper.scoreboard.numbers.StyledFormat
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import org.bukkit.craftbukkit.v1_17_R1.Spigot17Runtime
import org.bukkit.craftbukkit.v1_20_R3.JsonPaperRuntime
import org.bukkit.craftbukkit.v1_20_R3.PaperRuntime
import java.lang.reflect.InvocationTargetException
import java.util.function.BiConsumer

// Bukkit classes inside these jars are incompatible with MockBukkit's API.
// Keep the original CraftScoreboard conversions, NMS packet constructors,
// PLAY registry and packet writers together on the other side of the loader.
internal class ScoreboardPackets(version: String, private val output: BiConsumer<Int, ByteArray>) {
    private val wire = paperProtocols[version]
    private val runtime = when (wire?.writerVersion) {
        "1.20.2" -> JsonPaperRuntime
        "1.20.4" -> PaperRuntime
        else -> null
    }
    private val spigot17 = if (version == "1.17.1") Spigot17Runtime.bridge(output) else null
    private val paper = runtime != null
    private val revision = requireNotNull(releases.single { it.version == (wire?.writerVersion ?: version) }.revision)
    private val loader = runtime?.serialize?.declaringClass?.classLoader ?: spigot17?.javaClass?.classLoader ?: spigot(version)
    private fun nms(name: String) = when {
        spigot17 == null -> loader.loadClass("net.minecraft.server.$revision.$name")
        name.startsWith("Packet") -> loader.loadClass("net.minecraft.network.protocol.game.$name")
        else -> loader.loadClass("net.minecraft.server.$name")
    }
    private fun game(name: String) = loader.loadClass("net.minecraft.network.protocol.game.Clientbound${name}Packet")
    private val board = (if (paper || spigot17 != null) loader.loadClass("net.minecraft.world.scores.Scoreboard") else nms("Scoreboard"))
        .getConstructor().newInstance()
    private val craft = loader.loadClass("org.bukkit.craftbukkit.$revision.scoreboard.CraftScoreboard")
        .getDeclaredConstructor(board.javaClass).apply { isAccessible = true }.newInstance(board)
    private val objectives = mutableMapOf<String, Any>()
    private val teams = mutableMapOf<String, Any>()
    private val json = wire?.nbt == false || (!paper && version.substringAfter('.').substringBefore('.').toInt() >= 13)

    private fun Any.call(name: String, vararg args: Any) = try {
        javaClass.getMethod(name, *args.map { it.javaClass }.toTypedArray())
            .apply { isAccessible = true }.invoke(this, *args)
    } catch (failure: InvocationTargetException) {
        throw failure.targetException
    }

    fun createObjective(name: String, title: String) {
        objectives[name] = if (paper || spigot17 != null) {
            craft.call("registerNewObjective", name, "dummy", title)
        } else {
            craft.call("registerNewObjective", name, "dummy")
        }
    }

    fun unregisterObjective(name: String) {
        objectives.getValue(name).call("unregister")
        objectives.remove(name)
    }

    fun component(name: String, value: Component, heading: Boolean) {
        val gson = loader.loadClass("net.kyori.adventure.text.serializer.gson.GsonComponentSerializer")
        val json = GsonComponentSerializer.gson().serialize(value.forPaperWriter())
        val text = gson.getMethod("deserialize", Any::class.java).invoke(gson.getMethod("gson").invoke(null), json)
        val owner = if (heading) objectives.getValue(name) else teams.getValue(name)
        owner.javaClass.getMethod(if (heading) "displayName" else "prefix", loader.loadClass("net.kyori.adventure.text.Component"))
            .apply { isAccessible = true }.invoke(owner, text)
        if (!heading) team(name, 2)
    }

    fun title(name: String, title: String) {
        objectives.getValue(name).call("setDisplayName", title)
    }

    fun objective(name: String, mode: Int) {
        val objective = board.call("getObjective", name)
        val type = if (paper) game("SetObjective") else nms("PacketPlayOutScoreboardObjective")
        send(type.getConstructor(objective.javaClass, Int::class.java).newInstance(objective, mode))
    }

    fun display(name: String) {
        val objective = board.call("getObjective", name)
        if (paper) {
            val slot = loader.loadClass("net.minecraft.world.scores.DisplaySlot")
            send(
                game("SetDisplayObjective").getConstructor(slot, objective.javaClass)
                    .newInstance(slot.getField("SIDEBAR").get(null), objective),
            )
        } else {
            send(
                nms("PacketPlayOutScoreboardDisplayObjective").getConstructor(Int::class.java, objective.javaClass)
                    .newInstance(1, objective),
            )
        }
    }

    fun createTeam(name: String) {
        teams[name] = craft.call("registerNewTeam", name)
        team(name, 0)
    }

    fun unregisterTeam(name: String) {
        teams.getValue(name).call("unregister")
        teams.remove(name)
    }

    fun modifyTeam(name: String, method: String, value: String) {
        teams.getValue(name).call(method, value)
        team(name, 2)
    }

    fun member(name: String, entry: String) {
        teams.getValue(name).call("addEntry", entry)
        team(name, 3, entry)
    }

    fun team(name: String, mode: Int, entry: String? = null) {
        val team = board.call(if (paper) "getPlayerTeam" else "getTeam", name)
        if (wire != null && wire.teamEncoding != TeamEncoding.STRINGS && mode in listOf(0, 2)) {
            val bytes = PaperRuntime.teamWriter.invoke(null, team, mode, wire.teamEncoding == TeamEncoding.OPTIONAL_COLOR)
            output.accept(wire.team, bytes as ByteArray)
        } else if (spigot17 != null) {
            Spigot17Runtime.team.invoke(spigot17, team, mode, entry)
        } else if (paper) {
            val type = game("SetPlayerTeam")
            send(
                when (mode) {
                    1 -> type.getMethod("createRemovePacket", team.javaClass).invoke(null, team)

                    3 -> {
                        val action = loader.loadClass(type.name + "\$Action")
                        type.getMethod("createPlayerPacket", team.javaClass, String::class.java, action)
                            .invoke(null, team, entry, action.getField("ADD").get(null))
                    }

                    else -> type.getMethod("createAddOrModifyPacket", team.javaClass, Boolean::class.java)
                        .invoke(null, team, mode == 0)
                },
            )
        } else {
            val type = nms("PacketPlayOutScoreboardTeam")
            send(
                if (entry == null) {
                    type.getConstructor(team.javaClass, Int::class.java).newInstance(team, mode)
                } else {
                    type.getConstructor(team.javaClass, Collection::class.java, Int::class.java).newInstance(team, listOf(entry), mode)
                },
            )
        }
    }

    val scoreFormats get() = paper && !json

    fun score(name: String, entry: String, value: Int, first: Boolean, format: NumberFormat?) {
        when {
            scoreFormats -> {
                val fixed = (format as? FixedFormat)?.component()
                val styled = (format as? StyledFormat)?.let { Component.text("0").style(it.style()) }
                val serializer = GsonComponentSerializer.gson()
                send(
                    PaperRuntime.scoreWriter.invoke(
                        null,
                        entry,
                        name,
                        value,
                        format != null,
                        fixed?.forPaperWriter()?.let(serializer::serialize),
                        styled?.forPaperWriter()?.let(serializer::serialize),
                    ),
                )
            }

            json -> {
                if (first && value != 0) scorePacket(name, entry, 0)
                scorePacket(name, entry, value)
            }

            else -> {
                val score = board.call("getPlayerScoreForObjective", entry, board.call("getObjective", name))
                score.javaClass.getMethod("setScore", Int::class.java).invoke(score, value)
                send(nms("PacketPlayOutScoreboardScore").getConstructor(score.javaClass).newInstance(score))
            }
        }
    }

    fun reset(entry: String) = when {
        paper && !json -> send(game("ResetScore").getConstructor(String::class.java, String::class.java).newInstance(entry, null))
        json -> scorePacket(null, entry, 0)
        else -> send(nms("PacketPlayOutScoreboardScore").getConstructor(String::class.java).newInstance(entry))
    }

    private fun scorePacket(name: String?, entry: String, value: Int) {
        val actions = if (paper) loader.loadClass("net.minecraft.server.ServerScoreboard\$Method") else nms("ScoreboardServer\$Action")
        val type = if (paper) game("SetScore") else nms("PacketPlayOutScoreboardScore")
        val action = if (spigot17 != null) {
            actions.enumConstants[if (name == null) 1 else 0]
        } else {
            actions.getField(if (name == null) "REMOVE" else "CHANGE").get(null)
        }
        send(
            type.constructors.single { it.parameterCount == 4 }
                .newInstance(action, name, entry, value),
        )
    }

    private val scoreboardOutput = BiConsumer<Int, ByteArray> { id, bytes ->
        val paper = paperProtocols.getValue(requireNotNull(wire).writerVersion)
        val target = when (id) {
            paper.objective -> wire.objective
            paper.display -> wire.display
            paper.team -> wire.team
            paper.score -> wire.score
            paper.reset -> wire.reset
            else -> error("Unexpected scoreboard packet $id")
        }
        output.accept(target, bytes)
    }

    private fun send(packet: Any) {
        if (spigot17 != null) {
            Spigot17Runtime.send.invoke(spigot17, packet)
            return
        }
        if (runtime != null) {
            runtime.serialize.invoke(null, packet, scoreboardOutput)
            return
        }
        sendSpigot(packet, output)
    }
}
