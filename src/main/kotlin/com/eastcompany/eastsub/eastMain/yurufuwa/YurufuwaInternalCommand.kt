package com.eastcompany.eastsub.eastMain.yurufuwa

import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player

class YurufuwaInternalCommand {

    fun register(commands: Commands) {
        commands.register(
            Commands.literal("yurufuwa_internal")
                .then(
                    Commands.literal("vote_yes")
                        .executes { context ->
                            handleVote(context.source.executor as? Player, isYes = true)
                            1
                        }
                )
                .then(
                    Commands.literal("vote_no")
                        .executes { context ->
                            handleVote(context.source.executor as? Player, isYes = false)
                            1
                        }
                )
                .build(),
            "内部処理用の投票コマンド"
        )
    }

    private fun handleVote(sender: Player?, isYes: Boolean) {
        if (sender == null) return

        val session = VoteManager.currentSession
        if (session == null) {
            sender.sendMessage(Component.text("現在進行中の投票はありません。").color(NamedTextColor.RED))
            return
        }

        if (session.voters.contains(sender.uniqueId)) {
            sender.sendMessage(Component.text("あなたは既に投票しています。").color(NamedTextColor.RED))
            return
        }

        session.voters.add(sender.uniqueId)
        if (isYes) {
            session.yesVotes++
            sender.sendMessage(Component.text("賛成に投票しました。").color(NamedTextColor.GREEN))
        } else {
            session.noVotes++
            sender.sendMessage(Component.text("反対に投票しました。").color(NamedTextColor.RED))
        }
    }
}