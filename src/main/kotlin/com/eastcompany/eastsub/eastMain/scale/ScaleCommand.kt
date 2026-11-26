package com.eastcompany.eastsub.eastMain.scale

import io.papermc.paper.command.brigadier.BasicCommand
import io.papermc.paper.command.brigadier.CommandSourceStack
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.attribute.Attribute
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

class ScaleCommand : BasicCommand {

    override fun execute(sourceStack: CommandSourceStack, args: Array<out String>) {
        val player = sourceStack.executor as? Player ?: run {
            sourceStack.sender.sendMessage(
                Component.text("このコマンドはプレイヤーのみ実行できます。", NamedTextColor.RED)
            )
            return
        }

        // 引数がない場合：特殊な骨粉を付与
        if (args.isEmpty()) {
            giveSpecialBoneMeal(player)
            return
        }

        // 引数が1つではない場合（2つ以上の場合）
        if (args.size != 1) {
            player.sendActionBar(Component.text("使い方: /scale [0-10の数字] または 引数なし", NamedTextColor.RED))
            return
        }

        val scaleValue = args[0].toDoubleOrNull()
        if (scaleValue == null || scaleValue !in 0.25..10.0) {
            player.sendActionBar(Component.text("サイズは 0.25 から 10 の間の数値を入力してください。", NamedTextColor.RED))
            return
        }

        val scaleAttribute = player.getAttribute(Attribute.SCALE)
        if (scaleAttribute != null) {
            scaleAttribute.baseValue = scaleValue
            player.sendActionBar(Component.text("サイズを ${scaleValue} に変更しました！", NamedTextColor.DARK_GREEN))
        } else {
            player.sendActionBar(Component.text("サイズ変更に対応していないサーバーバージョンです。", NamedTextColor.RED))
        }
    }

    /**
     * 特殊な骨粉をプレイヤーに付与するメソッド
     */
    private fun giveSpecialBoneMeal(player: Player) {
        val boneMeal = ItemStack(Material.BONE_MEAL, 1)

        boneMeal.editMeta { meta ->
            // 1. アイテム名を「サイズ変更ツール」に変更（斜体を無効化するために、装飾をクリアするか明示的に指定）
            meta.displayName(
                Component.text("サイズ変更ツール", NamedTextColor.GOLD)
                    .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false)
            )

            // 2. 特殊タグをPersistentDataContainerに追加
            // ※ "east_plugin" はプラグイン固有の識別子です。イベントクラス側と統一してください。
            val keyCantUse = NamespacedKey("east_plugin", "cant_use")
            val keyScale = NamespacedKey("east_plugin", "scale")

            meta.persistentDataContainer.set(keyCantUse, PersistentDataType.BOOLEAN, true)
            meta.persistentDataContainer.set(keyScale, PersistentDataType.BOOLEAN, true)

            // 3. エンチャントエフェクト（光沢）を追加して隠す
            meta.addEnchant(Enchantment.UNBREAKING, 1, true)
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS)
        }

        val leftover = player.inventory.addItem(boneMeal)
        if (leftover.isNotEmpty()) {
            leftover.values.forEach { item ->
                player.world.dropItemNaturally(player.location, item)
            }
        }

        sendUsageMessage(player)

    }

    override fun suggest(sourceStack: CommandSourceStack, args: Array<out String>): Collection<String> {
        return emptyList()
    }

    private fun sendUsageMessage(player: Player) {
        player.sendMessage(Component.text("━━━━━━━━━━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_AQUA))
        player.sendMessage(Component.text("        ✦ サイズ変更ツール ✦", NamedTextColor.GOLD))
        player.sendMessage(Component.text("━━━━━━━━━━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_AQUA))

        player.sendMessage(Component.text("【使い方】", NamedTextColor.YELLOW))
        player.sendMessage(Component.text("① サイズ変更ツールを手に持つ", NamedTextColor.WHITE))
        player.sendMessage(Component.text("② 対象に視線を合わせる", NamedTextColor.WHITE))
        player.sendMessage(
            Component.text("   対象：", NamedTextColor.GRAY)
                .append(Component.text("動物・モンスター・ItemDisplay", NamedTextColor.AQUA))
        )
        player.sendMessage(
            Component.text("   距離：", NamedTextColor.GRAY)
                .append(Component.text("7マス以内", NamedTextColor.GREEN))
        )

        player.sendMessage(Component.text("【操作方法】", NamedTextColor.YELLOW))
        player.sendMessage(
            Component.text("  右クリック       ▶ ", NamedTextColor.GRAY)
                .append(Component.text("拡大 ⬆", NamedTextColor.GREEN))
        )
        player.sendMessage(
            Component.text("  シフト＋右クリック ▶ ", NamedTextColor.GRAY)
                .append(Component.text("縮小 ⬇", NamedTextColor.RED))
        )

        player.sendMessage(Component.text("【サイズ制限】", NamedTextColor.YELLOW))
        player.sendMessage(
            Component.text("  最小：", NamedTextColor.GRAY)
                .append(Component.text("0.1", NamedTextColor.AQUA))
                .append(Component.text("  /  最大：", NamedTextColor.GRAY))
                .append(Component.text("10.0", NamedTextColor.AQUA))
        )
        player.sendMessage(
            Component.text("  変更幅：", NamedTextColor.GRAY)
                .append(Component.text("1回につき 0.1（長押しで最大 0.3）", NamedTextColor.GOLD))
        )

        player.sendMessage(Component.text("━━━━━━━━━━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_AQUA))
    }
}