package com.eastcompany.eastsub.eastMain.yurufuwa

import io.papermc.paper.command.brigadier.Commands
import io.papermc.paper.command.brigadier.argument.ArgumentTypes
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitRunnable

class YurufuwaCommand(private val plugin: JavaPlugin) {

    fun register(commands: Commands) {
        val node = Commands.literal("yurufuwa")
            .then(
                Commands.argument("target", ArgumentTypes.player())
                    .executes { context ->
                        val source = context.source
                        val sender = source.executor as? Player ?: return@executes 0

                        val selector = context.getArgument("target", PlayerSelectorArgumentResolver::class.java)
                        val targetPlayer = selector.resolve(source).firstOrNull() ?: run {
                            sender.sendMessage(Component.text("プレイヤーが見つかりません。").color(NamedTextColor.RED))
                            return@executes 0
                        }

                        startVote(sender, targetPlayer)
                        1
                    }
            )
            .then(
                Commands.literal("vote_yes")
                    .executes { context ->
                        handleVoteClick(context.source.executor as? Player, isYes = true)
                        1
                    }
            )
            .then(
                Commands.literal("vote_no")
                    .executes { context ->
                        handleVoteClick(context.source.executor as? Player, isYes = false)
                        1
                    }
            )
            .build()

        commands.register(node, "プレイヤーに対するチャット制限の投票システム")
    }

    private fun startVote(initiator: Player, target: Player) {
        if (VoteManager.currentSession != null) {
            initiator.sendMessage(Component.text("現在、別の投票が進行中です。").color(NamedTextColor.RED))
            return
        }

        if (initiator.uniqueId == target.uniqueId) {
            initiator.sendMessage(Component.text("自分自身を対象に投票を開始することはできません。").color(NamedTextColor.RED))
            return
        }

        // 投票可能な最大人数（ターゲット以外のオンラインプレイヤー数。最低1人）
        val maxVoters = (Bukkit.getOnlinePlayers().size - 1).coerceAtLeast(1)

        // 初期状態のボスバー作成
        val bossBarTitle = Component.text("【投票】 ${target.name} のチャット制限 (賛成: 0 | 反対: 0)")
            .color(NamedTextColor.YELLOW)
        val bossBar = BossBar.bossBar(bossBarTitle, 1.0f, BossBar.Color.RED, BossBar.Overlay.PROGRESS)

        val session = VoteSession(
            initiator = initiator.uniqueId,
            target = target.uniqueId,
            bossBar = bossBar,
            maxPossibleVoters = maxVoters
        )
        VoteManager.currentSession = session

        for (onlinePlayer in Bukkit.getOnlinePlayers()) {
            onlinePlayer.showBossBar(bossBar)
        }

        // --- わかりやすい開始チャットメッセージの構築 ---
        val border = Component.text("=========================================")
            .color(NamedTextColor.GOLD).decorate(TextDecoration.BOLD)

        val broadcastMsg = Component.text()
            .append(Component.newline())
            .append(border)
            .append(Component.newline())
            .append(Component.text(" ⚖ 投票が開始されました ⚖").color(NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
            .append(Component.newline())
            .append(Component.text(" 発起人: ").color(NamedTextColor.GRAY))
            .append(Component.text(initiator.name).color(NamedTextColor.WHITE))
            .append(Component.newline())
            .append(Component.text(" 対象者: ").color(NamedTextColor.GRAY))
            .append(Component.text("[ ${target.name} に対する一時チャット制限 ]").color(NamedTextColor.RED).decorate(TextDecoration.UNDERLINED))
            .append(Component.newline().append(Component.newline()))
            .append(Component.text(" 下のボタンをクリックして投票してください（制限時間: 1分）").color(NamedTextColor.GRAY))
            .append(Component.newline().append(Component.newline()))
            // 賛成ボタン
            .append(
                Component.text("  [ 🟢 賛成 ]  ")
                    .color(NamedTextColor.GREEN)
                    .decorate(TextDecoration.BOLD)
                    .clickEvent(ClickEvent.runCommand("/yurufuwa vote_yes"))
                    .hoverEvent(HoverEvent.showText(Component.text("クリックしてチャット制限に賛成する").color(NamedTextColor.GREEN)))
            )
            // 間隔
            .append(Component.text("    "))
            // 反対ボタン
            .append(
                Component.text("  [ 🔴 反対 ]  ")
                    .color(NamedTextColor.RED)
                    .decorate(TextDecoration.BOLD)
                    .clickEvent(ClickEvent.runCommand("/yurufuwa vote_no"))
                    .hoverEvent(HoverEvent.showText(Component.text("クリックしてチャット制限に反対する").color(NamedTextColor.RED)))
            )
            .append(Component.newline())
            .append(border)
            .append(Component.newline())
            .build()

        Bukkit.broadcast(broadcastMsg)

        // 1分間タイマータスク
        object : BukkitRunnable() {
            var timeLeft = 60
            override fun run() {
                val current = VoteManager.currentSession
                if (current == null) {
                    cancel()
                    return
                }

                if (timeLeft <= 0) {
                    endVote(current)
                    cancel()
                    return
                }

                timeLeft--
                current.bossBar.progress(timeLeft / 60.0f)
            }
        }.runTaskTimer(plugin, 0L, 20L)
    }

    private fun handleVoteClick(voter: Player?, isYes: Boolean) {
        if (voter == null) return
        val session = VoteManager.currentSession ?: run {
            voter.sendMessage(Component.text("現在進行中の投票はありません。").color(NamedTextColor.RED))
            return
        }

        if (session.target == voter.uniqueId) {
            voter.sendMessage(Component.text("自分に対する投票には参加できません。").color(NamedTextColor.RED))
            return
        }

        if (session.voters.contains(voter.uniqueId)) {
            voter.sendMessage(Component.text("あなたは既に投票しています。").color(NamedTextColor.RED))
            return
        }

        // 投票の記録
        session.voters.add(voter.uniqueId)
        if (isYes) {
            session.yesVotes++
            voter.sendMessage(Component.text("🟢 賛成に投票しました。").color(NamedTextColor.GREEN))
        } else {
            session.noVotes++
            voter.sendMessage(Component.text("🔴 反対に投票しました。").color(NamedTextColor.RED))
        }

        // ボスバーのタイトルをリアルタイムで更新
        val targetPlayer = Bukkit.getPlayer(session.target)
        val targetName = targetPlayer?.name ?: "プレイヤー"
        session.bossBar.name(
            Component.text()
                .append(Component.text("⚖ 投票: ").color(NamedTextColor.GOLD))
                .append(Component.text(targetName).color(NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text(" のチャット制限 ➔ ").color(NamedTextColor.YELLOW))
                .append(Component.text("🟢 ${session.yesVotes}").color(NamedTextColor.GREEN))
                .append(Component.text(" | ").color(NamedTextColor.GRAY))
                .append(Component.text("🔴 ${session.noVotes}").color(NamedTextColor.RED))
                .build()
        )

        // 全員が投票したかチェック
        if (session.voters.size >= session.maxPossibleVoters) {
            endVote(session)
        }
    }

    private fun endVote(session: VoteSession) {
        if (VoteManager.currentSession == null) return
        VoteManager.currentSession = null

        for (onlinePlayer in Bukkit.getOnlinePlayers()) {
            onlinePlayer.hideBossBar(session.bossBar)
        }

        val targetPlayer = Bukkit.getPlayer(session.target)
        val targetName = targetPlayer?.name ?: "オフラインのプレイヤー"
        val isPassed = session.yesVotes > session.noVotes

        val border = Component.text("=========================================")
            .color(NamedTextColor.GOLD).decorate(TextDecoration.BOLD)

        // Builderパターンを正しく修正
        val resultMsgBuilder = Component.text()
            .append(Component.newline())
            .append(border)
            .append(Component.newline())
            .append(Component.text(" ⚖ 投票が締め切られました ⚖").color(NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
            .append(Component.newline())
            .append(Component.text(" 最終結果: ").color(NamedTextColor.GRAY))
            .append(Component.text("賛成 ${session.yesVotes} 票 ").color(NamedTextColor.GREEN))
            .append(Component.text(" / "))
            .append(Component.text("反対 ${session.noVotes} 票\n").color(NamedTextColor.RED))

        if (isPassed && targetPlayer != null) {
            resultMsgBuilder.append(Component.text(" 🔴 投票は【可決】されました。${targetName} を10分間チャット制限します。").color(NamedTextColor.GREEN))

            VoteManager.mutedPlayers.add(targetPlayer.uniqueId)

            object : BukkitRunnable() {
                override fun run() {
                    VoteManager.mutedPlayers.remove(session.target)
                    val p = Bukkit.getPlayer(session.target)
                    p?.sendMessage(Component.text("チャット制限が解除されました。").color(NamedTextColor.GREEN))
                }
            }.runTaskLater(plugin, 12000L) // 10分
        } else {
            resultMsgBuilder.append(Component.text(" 🟢 投票は【否決】されました。チャット制限は行われません。").color(NamedTextColor.RED))
        }

        resultMsgBuilder.append(Component.newline())
        resultMsgBuilder.append(border)
        resultMsgBuilder.append(Component.newline())

        Bukkit.broadcast(resultMsgBuilder.build())
    }

}