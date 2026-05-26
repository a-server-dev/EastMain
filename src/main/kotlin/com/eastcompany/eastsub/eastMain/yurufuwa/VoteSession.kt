package com.eastcompany.eastsub.eastMain.yurufuwa

import net.kyori.adventure.bossbar.BossBar
import java.util.UUID

data class VoteSession(
    val initiator: UUID,
    val target: UUID,
    val voters: MutableSet<UUID> = mutableSetOf(),
    var yesVotes: Int = 0,
    var noVotes: Int = 0,
    val bossBar: BossBar,
    val maxPossibleVoters: Int
)

object VoteManager {
    var currentSession: VoteSession? = null
    val mutedPlayers = mutableSetOf<UUID>()
}