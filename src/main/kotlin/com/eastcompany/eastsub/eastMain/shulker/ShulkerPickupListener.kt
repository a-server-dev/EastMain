package com.eastcompany.eastsub.eastMain.shulker

import net.coreprotect.CoreProtectAPI
import org.bukkit.Material
import org.bukkit.block.ShulkerBox
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BlockStateMeta

class ShulkerPickupListener(
    private val coreProtectAPI: CoreProtectAPI?,
    private val boltHook: BoltHook?
) : Listener {

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onPlayerInteract(event: PlayerInteractEvent) {
        val player = event.player

        // メインハンド・オフハンドで2回発火するのでメインハンドだけ処理
        if (event.hand != EquipmentSlot.HAND) return
        if (!player.isSneaking) return
        if (player.inventory.itemInMainHand.type != Material.AIR) return
        if (event.action != Action.RIGHT_CLICK_BLOCK) return

        val clickedBlock = event.clickedBlock ?: return
        if (!clickedBlock.type.name.contains("SHULKER_BOX")) return

        // Bolt: 所有者(またはバイパス権限)以外は回収させない
        if (boltHook != null && !boltHook.canRemove(clickedBlock, player)) {
            player.sendMessage("§cこのシュルカーボックスは保護されています。")
            return // キャンセルしないので通常動作(開く等)に任せる
        }

        val shulkerBox = clickedBlock.state as? ShulkerBox ?: return
        val shulkerItem = ItemStack(shulkerBox.type)
        val meta = shulkerItem.itemMeta as? BlockStateMeta ?: return

        // 失敗しうる処理が済んでからキャンセルする
        event.isCancelled = true

        meta.blockState = shulkerBox
        shulkerItem.itemMeta = meta

        coreProtectAPI?.logRemoval(player.name, shulkerBox)

        // 素手が前提なので、メインハンドに直接持たせる
        player.inventory.setItemInMainHand(shulkerItem)

        // ブロックを消す直前に Bolt の保護を解除
        boltHook?.release(clickedBlock)

        clickedBlock.type = Material.AIR

        player.updateInventory()
    }
}