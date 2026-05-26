package com.eastcompany.eastsub.eastMain.item

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

class CantUseItemListener : Listener {

    // コマンドクラスと同一のNamespacedKeyを指定
    private val cantUseKey = NamespacedKey("east_plugin", "cant_use")

    /**
     * 指定されたItemStackが "cant_use" タグを持っているか判定するヘルパー関数
     */
    private fun isCantUseItem(item: ItemStack?): Boolean {
        if (item == null || !item.hasItemMeta()) return false
        return item.itemMeta.persistentDataContainer.has(cantUseKey, PersistentDataType.BOOLEAN)
    }

    /**
     * 1. 右クリック（使用）の禁止
     */
    @EventHandler
    fun onPlayerInteract(event: PlayerInteractEvent) {
        val item = event.item ?: return

        // "cant_use"タグを持っている場合
        if (isCantUseItem(item)) {
            // 右クリックアクション（ブロック右クリック / 空気右クリック）をキャンセル
            if (event.action == Action.RIGHT_CLICK_AIR || event.action == Action.RIGHT_CLICK_BLOCK) {
                event.isCancelled = true
                event.player.sendActionBar(Component.text("このアイテムは使用できません。", NamedTextColor.RED))
            }
        }
    }

    /**
     * 2. チェストなどに入れるのを禁止する
     */
    @EventHandler
    fun onInventoryClick(event: InventoryClickEvent) {
        val player = event.whoClicked as? Player ?: return
        val clickedInventory = event.clickedInventory ?: return

        // プレイヤー自身のインベントリ「以外」（チェスト、樽、ロバ、ホッパーなど）を開いているとき
        if (event.view.topInventory.type != InventoryType.CRAFTING && event.view.topInventory.type != InventoryType.PLAYER) {

            // パターンA: チェスト側のスロットへ直接「置こう」とした、またはチェスト側スロットでクリックした
            if (clickedInventory.type != InventoryType.PLAYER && isCantUseItem(event.cursor)) {
                event.isCancelled = true
                player.sendActionBar(Component.text("このアイテムはチェスト等に預けられません。", NamedTextColor.RED))
                return
            }

            // パターンB: プレイヤーインベントリ側で「シフトクリック」してチェストに送ろうとした
            if (event.isShiftClick && clickedInventory.type == InventoryType.PLAYER) {
                val currentItem = event.currentItem
                if (isCantUseItem(currentItem)) {
                    event.isCancelled = true
                    player.sendActionBar(Component.text("このアイテムはチェスト等に預けられません。", NamedTextColor.RED))
                    return
                }
            }

            // パターンC: ホットバーの数字キー（1~9）を押してチェストのスロットと入れ替えようとした場合
            if (event.click.isKeyboardClick && clickedInventory.type != InventoryType.PLAYER) {
                val hotbarItem = player.inventory.getItem(event.hotbarButton)
                if (isCantUseItem(hotbarItem)) {
                    event.isCancelled = true
                    player.sendActionBar(Component.text("このアイテムはチェスト等に預けられません。", NamedTextColor.RED))
                    return
                }
            }
        }
    }

    /**
     * 3. 捨てたら破棄（消滅）
     */
    @EventHandler
    fun onPlayerDropItem(event: PlayerDropItemEvent) {
        val itemDrop = event.itemDrop
        val itemStack = itemDrop.itemStack

        if (isCantUseItem(itemStack)) {
            // 地面にドロップされるエンティティ自体を削除（消滅）させる
            itemDrop.remove()
            event.player.sendActionBar(Component.text("サイズ変更ツールを破棄しました。", NamedTextColor.GRAY))
        }
    }
}