package com.eastcompany.eastsub.eastMain.scale

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.NamespacedKey
import org.bukkit.attribute.Attribute
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Transformation
import org.joml.Vector3f
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

class ScaleItemListener : Listener {

    private val scaleKey = NamespacedKey("east_plugin", "scale")

    private val MIN_SCALE = 0.1
    private val MAX_SCALE = 10.0

    // 長押し判定の設定
    private val HOLD_THRESHOLD_1 = 1000L
    private val HOLD_THRESHOLD_2 = 2000L
    private val HOLD_THRESHOLD_3 = 4000L

    // 4 tick = 約200ms。多少の遅延を考慮して250msに設定
    private val HOLD_INTERVAL_MS = 250L

    // プレイヤーごとのクリック時刻
    private val lastClickTime = mutableMapOf<java.util.UUID, Long>()
    private val holdStartTime = mutableMapOf<java.util.UUID, Long>()

    private fun isScaleItem(item: ItemStack?): Boolean {
        if (item == null || !item.hasItemMeta()) return false

        return item.itemMeta.persistentDataContainer
            .has(scaleKey, PersistentDataType.BOOLEAN)
    }

    @EventHandler
    fun onPlayerInteract(event: PlayerInteractEvent) {
        val player = event.player

        // 右クリック以外は無視
        if (
            event.action != Action.RIGHT_CLICK_AIR &&
            event.action != Action.RIGHT_CLICK_BLOCK
        ) return

        // サイズ変更ツールを持っているか確認
        if (!isScaleItem(event.item)) return

        // 通常右クリック：拡大
        // シフト＋右クリック：縮小
        val direction = if (player.isSneaking) -1 else 1

        // 通常のアイテム使用をキャンセル
        event.isCancelled = true

        val id = player.uniqueId
        val now = System.currentTimeMillis()

        // クリック更新が途切れたら長押しをリセット
        val last = lastClickTime[id]

        if (last == null || now - last > HOLD_INTERVAL_MS) {
            holdStartTime[id] = now
        }

        lastClickTime[id] = now

        val start = holdStartTime[id] ?: now
        val heldMillis = now - start

        // 長押し時間に応じて変更幅を増やす
        val step = when {
            heldMillis >= HOLD_THRESHOLD_3 -> 0.3
            heldMillis >= HOLD_THRESHOLD_2 -> 0.2
            heldMillis >= HOLD_THRESHOLD_1 -> 0.1
            else -> 0.1
        }

        // 視線の先7マス以内を探索
        val result = player.world.rayTraceEntities(
            player.eyeLocation,
            player.eyeLocation.direction,
            7.0,
            1.0
        ) { entity ->
            (entity is LivingEntity && entity !is Player) ||
                    entity is ItemDisplay
        }

        val target = result?.hitEntity ?: return

        // WorldGuard の保護エリアでは、許可された人だけが変えられる
        if (!WorldGuardScaleGuard.canScale(player, target)) {
            player.sendActionBar(
                Component.text(
                    "このエリアではサイズを変更できません。",
                    NamedTextColor.RED
                )
            )
            return
        }

        when (target) {
            is ItemDisplay -> changeItemDisplayScale(
                player, target, direction, step
            )

            is LivingEntity -> changeMobScale(
                player, target, direction, step
            )
        }
    }

    private fun calculateNewScale(
        current: Double,
        direction: Int,
        step: Double
    ): Double {
        val scale = current + step * direction
        val clamped = max(MIN_SCALE, min(MAX_SCALE, scale))

        return round(clamped * 10.0) / 10.0
    }

    private fun changeMobScale(
        player: Player,
        target: LivingEntity,
        direction: Int,
        step: Double
    ) {
        val attribute = target.getAttribute(Attribute.SCALE) ?: return

        val currentScale = attribute.baseValue
        val newScale = calculateNewScale(
            currentScale, direction, step
        )

        if (currentScale == newScale) return

        attribute.baseValue = newScale

        val mobName = target.customName()
            ?: Component.text(target.type.name)

        player.sendActionBar(
            Component.text()
                .append(mobName)
                .append(
                    Component.text(
                        " のサイズ: ",
                        NamedTextColor.GRAY
                    )
                )
                .append(
                    Component.text(
                        String.format("%.1f", newScale),
                        NamedTextColor.GREEN
                    )
                )
                .build()
        )
    }

    private fun changeItemDisplayScale(
        player: Player,
        target: ItemDisplay,
        direction: Int,
        step: Double
    ) {
        val transformation = target.transformation

        val currentScale = transformation.scale.x().toDouble()
        val newScale = calculateNewScale(
            currentScale, direction, step
        )

        if (currentScale == newScale) return

        target.transformation = Transformation(
            transformation.translation,
            transformation.leftRotation,
            Vector3f(
                newScale.toFloat(),
                newScale.toFloat(),
                newScale.toFloat()
            ),
            transformation.rightRotation
        )

        player.sendActionBar(
            Component.text()
                .append(Component.text("ItemDisplay"))
                .append(
                    Component.text(
                        " のサイズ: ",
                        NamedTextColor.GRAY
                    )
                )
                .append(
                    Component.text(
                        String.format("%.1f", newScale),
                        NamedTextColor.GREEN
                    )
                )
                .build()
        )
    }

    // プレイヤー退出時に記録を削除
    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        val id = event.player.uniqueId

        lastClickTime.remove(id)
        holdStartTime.remove(id)
    }
}