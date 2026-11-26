package com.eastcompany.eastsub.eastMain.lag

import io.papermc.paper.command.brigadier.BasicCommand
import io.papermc.paper.command.brigadier.CommandSourceStack
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.Chunk
import org.bukkit.World
import org.bukkit.command.CommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import java.util.Locale

/**
 * ラグ調査用コマンド
 *
 * /lagcheck                 … TPS / MSPT と全ワールドの概要
 * /lagcheck near [チャンク]  … 周辺のモブ情報（半径はチャンク数＝描画距離と同じ単位。省略時は自分の描画距離）
 * /lagcheck world [ワールド] … ワールド全体のモブ数（種類別・多いチャンク）
 */
class LagCheckCommand : BasicCommand {

    companion object {
        private const val MAX_RADIUS = 32   // 描画距離の上限と同じ
        private const val TOP_TYPES = 10
        private const val TOP_CHUNKS = 5
    }

    override fun permission(): String = "eastmain.lagcheck"

    override fun execute(source: CommandSourceStack, args: Array<out String>) {
        val sender = source.sender

        when (args.getOrNull(0)?.lowercase(Locale.ROOT)) {
            null -> showSummary(sender)
            "near" -> showNear(source, args.getOrNull(1))
            "world" -> showWorld(source, args.getOrNull(1))
            else -> sendUsage(sender)
        }
    }

    override fun suggest(source: CommandSourceStack, args: Array<out String>): Collection<String> {
        return when (args.size) {
            0 -> listOf("near", "world")
            1 -> listOf("near", "world").filter { it.startsWith(args[0], ignoreCase = true) }
            2 -> when (args[0].lowercase(Locale.ROOT)) {
                "near" -> listOf("4", "8", "12", "16", "32")
                "world" -> Bukkit.getWorlds().map { it.name }
                    .filter { it.startsWith(args[1], ignoreCase = true) }
                else -> emptyList()
            }
            else -> emptyList()
        }
    }

    // ---------------------------------------------------------------- 概要

    private fun showSummary(sender: CommandSender) {
        val tps = Bukkit.getTPS()
        val mspt = Bukkit.getAverageTickTime()

        header(sender, "ラグチェック 概要")
        sender.sendMessage(
            label("TPS (1m/5m/15m): ")
                .append(tpsText(tps[0])).append(gray(" / "))
                .append(tpsText(tps[1])).append(gray(" / "))
                .append(tpsText(tps[2]))
        )
        sender.sendMessage(
            label("MSPT: ").append(
                Component.text(
                    String.format("%.1f ms", mspt),
                    if (mspt < 40) NamedTextColor.GREEN else if (mspt < 50) NamedTextColor.YELLOW else NamedTextColor.RED
                )
            )
        )

        for (world in Bukkit.getWorlds()) {
            val entities = world.entities
            val living = entities.count { it is LivingEntity && it !is Player }
            sender.sendMessage(
                Component.text("▸ ${world.name}", NamedTextColor.AQUA)
                    .append(gray("  チャンク: ")).append(num(world.loadedChunks.size))
                    .append(gray("  エンティティ: ")).append(num(entities.size))
                    .append(gray("  モブ: ")).append(num(living))
                    .append(gray("  プレイヤー: ")).append(num(world.playerCount))
                    .clickEvent(ClickEvent.runCommand("/lagcheck world ${world.name}"))
                    .hoverEvent(HoverEvent.showText(gray("クリックで詳細を表示")))
            )
        }
        sender.sendMessage(gray("/lagcheck near [チャンク] | /lagcheck world [ワールド]"))
    }

    // ---------------------------------------------------------------- 周辺

    private fun showNear(source: CommandSourceStack, radiusArg: String?) {
        val sender = source.sender
        val player = source.executor as? Player ?: run {
            sender.sendMessage(Component.text("near はプレイヤーのみ実行できます。", NamedTextColor.RED))
            return
        }

        // 省略時はそのプレイヤーの描画距離（チャンク）
        val radius = if (radiusArg == null) {
            player.viewDistance
        } else {
            radiusArg.toIntOrNull()?.takeIf { it in 1..MAX_RADIUS } ?: run {
                sender.sendMessage(Component.text("半径は 1〜$MAX_RADIUS のチャンク数で指定してください。", NamedTextColor.RED))
                return
            }
        }

        val world = player.world
        val center = player.location.chunk
        val chunks = mutableListOf<Chunk>()
        for (dx in -radius..radius) {
            for (dz in -radius..radius) {
                val x = center.x + dx
                val z = center.z + dz
                // 未ロードのチャンクは読み込まない（ラグの原因になるため）
                if (world.isChunkLoaded(x, z)) chunks += world.getChunkAt(x, z)
            }
        }

        val entities = chunks.flatMap { it.entities.asList() }
        header(sender, "周辺のモブ（半径 ${radius} チャンク / ${radius * 16} ブロック）")
        sender.sendMessage(
            gray("ロード済みチャンク: ").append(num(chunks.size))
                .append(gray("  エンティティ: ")).append(num(entities.size))
                .append(gray("  モブ: ")).append(num(entities.count { it is LivingEntity && it !is Player }))
        )
        sendTypeRanking(sender, entities)
        sendChunkRanking(sender, world, chunks)
    }

    // ---------------------------------------------------------------- ワールド全体

    private fun showWorld(source: CommandSourceStack, worldArg: String?) {
        val sender = source.sender
        val world = if (worldArg != null) {
            Bukkit.getWorld(worldArg) ?: run {
                sender.sendMessage(Component.text("ワールド「$worldArg」が見つかりません。", NamedTextColor.RED))
                return
            }
        } else {
            (source.executor as? Player)?.world ?: run {
                sender.sendMessage(Component.text("コンソールからはワールド名を指定してください。", NamedTextColor.RED))
                return
            }
        }

        val chunks = world.loadedChunks.asList()
        val entities = world.entities
        header(sender, "ワールド全体: ${world.name}")
        sender.sendMessage(
            gray("ロード済みチャンク: ").append(num(chunks.size))
                .append(gray("  エンティティ: ")).append(num(entities.size))
                .append(gray("  モブ: ")).append(num(entities.count { it is LivingEntity && it !is Player }))
                .append(gray("  ブロックエンティティ: ")).append(num(chunks.sumOf { it.tileEntities.size }))
        )
        sendTypeRanking(sender, entities)
        sendChunkRanking(sender, world, chunks)
    }

    // ---------------------------------------------------------------- 表示部品

    private fun sendTypeRanking(sender: CommandSender, entities: List<Entity>) {
        sender.sendMessage(Component.text("【種類別 上位$TOP_TYPES】", NamedTextColor.YELLOW))
        val ranking = entities.groupingBy { it.type }.eachCount()
            .entries.sortedByDescending { it.value }.take(TOP_TYPES)
        if (ranking.isEmpty()) {
            sender.sendMessage(gray("  なし"))
            return
        }
        ranking.forEach { (type, count) ->
            sender.sendMessage(
                Component.text("  ${type.name.lowercase(Locale.ROOT)}", NamedTextColor.WHITE)
                    .append(gray(": ")).append(countText(count))
            )
        }
    }

    private fun sendChunkRanking(sender: CommandSender, world: World, chunks: List<Chunk>) {
        sender.sendMessage(Component.text("【エンティティが多いチャンク 上位$TOP_CHUNKS】", NamedTextColor.YELLOW))
        val ranking = chunks.map { it to it.entities.size }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(TOP_CHUNKS)
        if (ranking.isEmpty()) {
            sender.sendMessage(gray("  なし"))
            return
        }
        ranking.forEach { (chunk, count) ->
            val bx = chunk.x * 16 + 8
            val bz = chunk.z * 16 + 8
            val tp = "/execute in ${world.key.asString()} run tp @s $bx ~ $bz"
            sender.sendMessage(
                Component.text("  [${chunk.x}, ${chunk.z}]", NamedTextColor.AQUA)
                    .append(gray(" (x=$bx, z=$bz): "))
                    .append(countText(count))
                    .clickEvent(ClickEvent.suggestCommand(tp))
                    .hoverEvent(HoverEvent.showText(gray("クリックでテレポートコマンドを入力")))
            )
        }
    }

    private fun sendUsage(sender: CommandSender) {
        header(sender, "ラグチェック 使い方")
        sender.sendMessage(label("/lagcheck").append(gray(" … TPS とワールド概要")))
        sender.sendMessage(label("/lagcheck near [チャンク]").append(gray(" … 周辺のモブ（省略時は描画距離）")))
        sender.sendMessage(label("/lagcheck world [ワールド]").append(gray(" … ワールド全体のモブ数")))
    }

    private fun header(sender: CommandSender, title: String) {
        sender.sendMessage(Component.text("━━━━ $title ━━━━", NamedTextColor.GOLD))
    }

    private fun label(text: String) = Component.text(text, NamedTextColor.YELLOW)
    private fun gray(text: String) = Component.text(text, NamedTextColor.GRAY)
    private fun num(n: Int) = Component.text(n.toString(), NamedTextColor.WHITE)

    private fun countText(n: Int) = Component.text(
        n.toString(),
        when {
            n >= 200 -> NamedTextColor.RED
            n >= 50 -> NamedTextColor.YELLOW
            else -> NamedTextColor.GREEN
        }
    )

    private fun tpsText(tps: Double) = Component.text(
        String.format("%.1f", minOf(tps, 20.0)),
        when {
            tps >= 18 -> NamedTextColor.GREEN
            tps >= 15 -> NamedTextColor.YELLOW
            else -> NamedTextColor.RED
        }
    )
}
