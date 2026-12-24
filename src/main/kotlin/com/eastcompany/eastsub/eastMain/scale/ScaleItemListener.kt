package com.eastcompany.eastsub.eastMain.scale

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.NamespacedKey
import org.bukkit.attribute.Attribute
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import kotlin.math.max
import kotlin.math.min

class ScaleItemListener : Listener {

    private val scaleKey = NamespacedKey("east_plugin", "scale")

    private val MIN_SCALE = 0.01
    private val MAX_SCALE = 10.0
    private val STEP = 0.2

    private fun isScaleItem(item: ItemStack?): Boolean {
        if (item == null || !item.hasItemMeta()) return false
        return item.itemMeta.persistentDataContainer.has(scaleKey, PersistentDataType.BOOLEAN)
    }

    @EventHandler(ignoreCancelled = true)
    fun onPlayerItemHeld(event: PlayerItemHeldEvent) {
        val player = event.player
        val currentItem = player.inventory.getItem(event.previousSlot)

        // そもそも「サイズ変更ツール」を持っていなければ何もしない
        if (!isScaleItem(currentItem)) return

        // 【条件分岐】視線の先5マス以内にいる「プレイヤー以外のLivingEntity」をレイキャストで探索
        val rayTraceResult = player.world.rayTraceEntities(
            player.eyeLocation,      // 開始位置（プレイヤーの目の位置）
            player.location.direction, // 視線方向
            7.0                     // 最大距離（5マス以内）
        ) { entity ->
            // フィルター条件: LivingEntity であり、かつ プレイヤーではない場合のみ対象とする
            entity is LivingEntity && entity !is Player
        }

        // 対象のモブが見つからなかった場合は、キャンセルせず終了（通常通りスロットが切り替わる）
        val targetMob = rayTraceResult?.hitEntity as? LivingEntity ?: return

        if (!WorldGuardScaleGuard.canScaleMob(player, targetMob)) {
            player.sendActionBar(Component.text("このエリアではモブのサイズを変更できません。", NamedTextColor.RED))
            return
        }

        // --- ここから下は「対象のモブがいた場合」のみ実行される（条件合致） ---

        // 1. アイテム欄の切り替え（カーソル移動）をキャンセルして固定
        event.isCancelled = true

        // 2. ホイール（スロット）の移動方向を判定
        val previous = event.previousSlot
        val next = event.newSlot
        val isGoingRight = if (previous == 0 && next == 8) {
            false
        } else if (previous == 8 && next == 0) {
            true
        } else {
            next > previous
        }

        // 3. 対象モブのサイズ変更処理
        val scaleAttribute = targetMob.getAttribute(Attribute.SCALE) ?: return
        val currentScale = scaleAttribute.baseValue

        var newScale = if (!isGoingRight) {
            currentScale + STEP
        } else {
            currentScale - STEP
        }

        newScale = max(MIN_SCALE, min(MAX_SCALE, newScale))
        newScale = Math.round(newScale * 10.0) / 10.0

        if (scaleAttribute.baseValue != newScale) {
            scaleAttribute.baseValue = newScale

            // 対象モブの名前（カスタム名があればそれ、無ければデフォルトの種類名）を取得
            val mobName = if (targetMob.customName() != null) targetMob.customName() else Component.text(targetMob.type.name)

            // 変更内容をアクションバーへ通知
            player.sendActionBar(
                Component.text()
                    .append(mobName ?: Component.text("対象"))
                    .append(Component.text(" のサイズ: ", NamedTextColor.GRAY))
                    .append(Component.text(String.format("%.1f", newScale), NamedTextColor.GREEN))
                    .build()
            )
        }
    }

}