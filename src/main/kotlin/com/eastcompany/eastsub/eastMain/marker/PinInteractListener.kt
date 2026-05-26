package com.eastcompany.eastsub.eastMain.marker

import com.eastcompany.eastsub.eastMain.EastMain
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Interaction
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.inventory.EquipmentSlot
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PinInteractListener(private val plugin: EastMain) : Listener {

    @EventHandler
    fun onPlayerInteractEntity(event: PlayerInteractEntityEvent) {
        // メインハンドでのクリックのみ（二重発動防止）
        if (event.hand != EquipmentSlot.HAND) return

        // 右クリックしたエンティティが「Interaction（ピンの当たり判定）」であるか検証
        val interaction = event.rightClicked as? Interaction ?: return
        val interactionUuidStr = interaction.uniqueId.toString()

        val player = event.player

        // 非同期で安全に pin.yml のデータと照合
        Bukkit.getScheduler().runTaskAsynchronously(plugin, Runnable {
            val file = File(plugin.dataFolder, "pin.yml")
            if (!file.exists()) return@Runnable

            val yaml = YamlConfiguration.loadConfiguration(file)
            val pinsSection = yaml.getConfigurationSection("pins") ?: return@Runnable

            var foundPinName: String? = null
            var creator: String? = null
            var registeredAt: Long = 0

            // 保存されている interaction_uuid をループでスキャン
            for (pinKey in pinsSection.getKeys(false)) {
                val savedInterUuid = yaml.getString("pins.$pinKey.interaction_uuid")
                if (savedInterUuid == interactionUuidStr) {
                    foundPinName = pinKey
                    creator = yaml.getString("pins.$pinKey.creator")
                    registeredAt = yaml.getLong("pins.$pinKey.registered_at")
                    break
                }
            }

            // マッチするデータがあればアクションバーでプレイヤーに通知
            if (foundPinName != null && creator != null) {
                val sdf = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.JAPAN)
                val dateStr = sdf.format(Date(registeredAt))

                Bukkit.getScheduler().runTask(plugin, Runnable {
                    player.sendActionBar(
                        Component.text("【ピン情報】 ", NamedTextColor.GOLD)
                            .append(Component.text("名前: $foundPinName ", NamedTextColor.AQUA))
                            .append(Component.text("| 作成者: $creator ", NamedTextColor.GREEN))
                            .append(Component.text("| 日時: $dateStr", NamedTextColor.GRAY))
                    )
                })
            }
        })
    }
}