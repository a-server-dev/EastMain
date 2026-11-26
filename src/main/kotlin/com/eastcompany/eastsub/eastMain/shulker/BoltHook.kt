package com.eastcompany.eastsub.eastMain.shulker

import org.bukkit.Bukkit
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.popcraft.bolt.BoltAPI

/**
 * Bolt が導入されているときだけロードされるクラス。
 * BoltAPI への参照はここに閉じ込める。
 */
class BoltHook private constructor(private val api: BoltAPI) {

    companion object {
        fun create(): BoltHook? {
            val api = Bukkit.getServicesManager().load(BoltAPI::class.java) ?: return null
            return BoltHook(api)
        }
    }

    /** 保護がない、または所有者/バイパス権限があれば true */
    fun canRemove(block: Block, player: Player): Boolean {
        val protection = api.findProtection(block) ?: return true
        if (protection.owner == player.uniqueId) return true
        return player.hasPermission("eastmain.shulker.bypass")
    }

    /** ブロックを消す直前に呼ぶ。保護があれば削除 */
    fun release(block: Block) {
        val protection = api.findProtection(block) ?: return
        api.removeProtection(protection)
    }
}