package com.eastcompany.eastsub.eastMain.marker

import com.eastcompany.eastsub.eastMain.EastMain
import io.papermc.paper.command.brigadier.BasicCommand
import io.papermc.paper.command.brigadier.CommandSourceStack
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Display
import org.bukkit.entity.Interaction
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import java.awt.Image
import java.awt.image.BufferedImage
import java.io.File
import java.net.URI
import java.util.UUID
import java.util.regex.Pattern
import javax.imageio.ImageIO
import kotlin.text.startsWith

class PinCommand(private val plugin: EastMain) : BasicCommand {

    override fun execute(sourceStack: CommandSourceStack, args: Array<out String>) {
        val player = sourceStack.executor as? Player ?: run {
            sourceStack.sender.sendMessage(Component.text("プレイヤーのみ実行できます。", NamedTextColor.RED))
            return
        }

        if (Bukkit.getPluginManager().getPlugin("dynmap") == null || !DynmapManager.isEnabled) {
            player.sendMessage(Component.text("サーバーにDynmapが導入されていないか、有効化されていないためピンシステムは使用できません。", NamedTextColor.RED))
            return
        }

        if (args.isEmpty()) {
            player.sendMessage(Component.text("引数が不足しています。詳細な使い方は ", NamedTextColor.RED)
                .append(Component.text("/pin help", NamedTextColor.YELLOW))
                .append(Component.text(" を実行してください。", NamedTextColor.RED)))
            return
        }

        val subCommand = args[0]

        // ==========================================
        // 1. /pin create [ピンの名前] [登録済みアイコン名(省略可)]
        // ==========================================
        if (subCommand.equals("create", ignoreCase = true)) {
            if (args.size !in 2..3) {
                player.sendMessage(Component.text("使い方: /pin create [マーカー名] [選択のアイコン名(省略可)]", NamedTextColor.RED))
                return
            }

            val pinName = args[1]

            val yamlCheck = YamlConfiguration.loadConfiguration(
                File(plugin.dataFolder, "pin.yml")
            )
            if (yamlCheck.contains("pins.$pinName")) {
                player.sendMessage(Component.text("エラー:「$pinName」という名前のピンは既に存在します。", NamedTextColor.RED))
                return
            }

            val iconId = if (args.size == 3) args[2].lowercase() else "head_${player.name.lowercase()}"

            val loc = player.location.clone()

            player.sendMessage(Component.text("ピンを作成中...", NamedTextColor.YELLOW))

            Bukkit.getScheduler().runTaskAsynchronously(plugin, Runnable {
                val api = DynmapManager.markerApi
                var finalIconId = iconId

                if (api?.getMarkerIcon(finalIconId) == null) {
                    if (args.size == 3) {
                        sendFeedback(player, "アイコン「$iconId」は登録されていません。先に /pin addicon で登録してください。", NamedTextColor.RED)
                        return@Runnable
                    } else {
                        val headIcon = DynmapManager.registerPlayerHeadIcon(player.name)
                        if (headIcon == null) {
                            sendFeedback(player, "プレイヤーヘッドの取得に失敗したため、デフォルトアイコンを使用します。", NamedTextColor.YELLOW)
                            finalIconId = "building"
                        }
                    }
                }

                Bukkit.getScheduler().runTask(plugin, Runnable {

                    loc.yaw = 0F
                    loc.pitch = 0F
                    loc.y += 1.5

                    val interactionLoc = loc.clone().add(0.0, -0.25, 0.0)
                    val interaction = loc.world.spawn(interactionLoc, Interaction::class.java) { inter ->
                        inter.interactionWidth = 1.5f   // 横幅（文字の長さに合わせて広めにする）
                        inter.interactionHeight = 1.0f  // 高さ
                        inter.isResponsive = true      // プレイヤーが右クリックに反応できるようにする
                    }

                    val textDisplay = loc.world.spawn(loc, TextDisplay::class.java) { display ->
                        display.text(Component.text("『ピン』", NamedTextColor.GOLD).append(Component.text(pinName,
                            NamedTextColor.AQUA)))
                        display.billboard = Display.Billboard.CENTER
                        display.isSeeThrough = false
                        val transformation = display.transformation
                        transformation.scale.set(1.5f, 1.5f, 1.5f)
                        display.transformation = transformation
                    }

                    // ③ Dynmapにマーカーを設置
                    DynmapManager.createPinMarker(pinName, finalIconId, loc)

                    // ④ pin.yml に情報を書き込み（両方のUUIDを記録）
                    plugin.pinConfig.savePin(
                        pinName = pinName,
                        iconId = finalIconId,
                        creator = player.name,
                        world = loc.world.name,
                        x = loc.x, y = loc.y, z = loc.z,
                        displayUuid = textDisplay.uniqueId.toString(),
                        interactionUuid = interaction.uniqueId.toString()
                    )

                    player.sendMessage(Component.text("ピン「$pinName」を正常に作成しました！", NamedTextColor.GREEN))
                })
            })
            return
        }

        if (subCommand.equals("help", ignoreCase = true)) {
            player.sendMessage(Component.text("---------------------------------------------", NamedTextColor.GRAY))
            player.sendMessage(Component.text("       ★ EastMain ピンシステム ヘルプ ★       ", NamedTextColor.GOLD))
            player.sendMessage(Component.text("---------------------------------------------", NamedTextColor.GRAY))

            // 1. ピン作成
            player.sendMessage(
                Component.text("/pin create ", NamedTextColor.AQUA)
                    .append(Component.text("[名前] ", NamedTextColor.YELLOW))
                    .append(Component.text("[アイコン名] ", NamedTextColor.GREEN))
                    .append(Component.text("➔ 現在地にピンを作成 (省略時は自分の頭)", NamedTextColor.WHITE))
            )

            // 2. ピン削除
            player.sendMessage(
                Component.text("/pin delete ", NamedTextColor.AQUA)
                    .append(Component.text("[名前] ", NamedTextColor.YELLOW))
                    .append(Component.text("➔ 作成したピンをゲーム内&Webから削除", NamedTextColor.WHITE))
            )

            // 3. アイコン追加
            player.sendMessage(
                Component.text("/pin addicon ", NamedTextColor.AQUA)
                    .append(Component.text("[アイコン名] ", NamedTextColor.GREEN))
                    .append(Component.text("[URL] ", NamedTextColor.RED))
                    .append(Component.text("➔ Imgur等のURLからアイコンを登録", NamedTextColor.WHITE))
            )

            // 4. アイコン削除
            player.sendMessage(
                Component.text("/pin deleteicon ", NamedTextColor.AQUA)
                    .append(Component.text("[アイコン名] ", NamedTextColor.GREEN))
                    .append(Component.text("➔ 登録したカスタムアイコンを削除", NamedTextColor.WHITE))
            )

            // 管理者（OP）専用コマンド
            if (player.isOp) {
                player.sendMessage(Component.text("---------------------------------------------", NamedTextColor.DARK_GRAY))
                player.sendMessage(
                    Component.text("/scale ", NamedTextColor.RED)
                        .append(Component.text("[0-10] ", NamedTextColor.YELLOW))
                        .append(Component.text("➔ [管理者用] 自身のプレイヤーサイズを変更", NamedTextColor.LIGHT_PURPLE))
                )
            }
            player.sendMessage(Component.text("---------------------------------------------", NamedTextColor.GRAY))
            return
        }

        // ==========================================
        // 2. /pin delete [ピンの名前]
        // ==========================================
        if (subCommand.equals("delete", ignoreCase = true)) {
            if (args.size != 2) {
                player.sendMessage(Component.text("使い方: /pin delete [ピンの名前]", NamedTextColor.RED))
                return
            }

            val pinName = args[1]
            val yaml = YamlConfiguration.loadConfiguration(
                File(plugin.dataFolder, "pin.yml")
            )
            val path = "pins.$pinName"

            if (!yaml.contains(path)) {
                player.sendMessage(Component.text("「$pinName」という名前のピンは見つかりませんでした。", NamedTextColor.RED))
                return
            }

            if (!player.isOp) {
                val creator = yaml.getString("$path.creator")
                if (creator == null || !creator.equals(player.name, ignoreCase = true)) {
                    player.sendMessage(Component.text("他人の作成したピンを削除する権限がありません。", NamedTextColor.RED))
                    return
                }
            }

            // TextDisplay の削除
            val displayUuidStr = yaml.getString("$path.entity_uuid")
            if (displayUuidStr != null) {
                try {
                    Bukkit.getEntity(UUID.fromString(displayUuidStr))?.remove()
                } catch (e: Exception) {}
            }

            // 🔥 Interaction の削除
            val interactionUuidStr = yaml.getString("$path.interaction_uuid")
            if (interactionUuidStr != null) {
                try {
                    Bukkit.getEntity(UUID.fromString(interactionUuidStr))?.remove()
                } catch (e: Exception) {}
            }

            DynmapManager.unregisterPinMarker(pinName)
            plugin.pinConfig.deletePin(pinName)

            player.sendMessage(Component.text("ピン「$pinName」を完全に削除しました。", NamedTextColor.GREEN))
            return
        }

        // ==========================================
        // 3. /pin deleteicon [登録名]
        // ==========================================
        if (subCommand.equals("deleteicon", ignoreCase = true)) {
            if (args.size != 2) {
                player.sendMessage(Component.text("使い方: /pin deleteicon [登録名]", NamedTextColor.RED))
                return
            }

            val iconName = args[1]
            val iconId = iconName.lowercase()
            val configSection = plugin.pinConfig.getRegisteredIcons()

            if (!configSection.containsKey(iconId)) {
                player.sendMessage(Component.text("「$iconName」という名前のアイコンは見つかりませんでした。", NamedTextColor.RED))
                return
            }

            if (!player.isOp) {
                val creatorPath = "icons.$iconId.creator"
                val yaml = YamlConfiguration.loadConfiguration(
                    File(plugin.dataFolder, "pin.yml")
                )
                val creator = yaml.getString(creatorPath)

                if (creator == null || !creator.equals(player.name, ignoreCase = true)) {
                    player.sendMessage(Component.text("他人の作成したアイコンを削除する権限がありません。", NamedTextColor.RED))
                    return
                }
            }

            val removedFromDynmap = DynmapManager.unregisterIcon(iconId)
            val removedFromConfig = plugin.pinConfig.deleteIcon(iconId)

            if (removedFromDynmap || removedFromConfig) {
                player.sendMessage(Component.text("アイコン「$iconName」を完全に削除しました。", NamedTextColor.GREEN))
            } else {
                player.sendMessage(Component.text("削除処理に失敗しました。", NamedTextColor.RED))
            }
            return
        }

        // ==========================================
        // 4. /pin addicon [登録名] [URL]
        // ==========================================
        if (subCommand.equals("addicon", ignoreCase = true)) {
            if (args.size != 3) {
                player.sendMessage(Component.text("使い方: /pin addicon [登録名] [URL]", NamedTextColor.RED))
                return
            }

            val iconName = args[1]
            var urlString = args[2]

            urlString = convertImgurUrl(urlString)
            player.sendMessage(Component.text("画像を処理中...", NamedTextColor.YELLOW))

            Bukkit.getScheduler().runTaskAsynchronously(plugin, Runnable {
                try {
                    val url = URI(urlString).toURL()
                    var image = ImageIO.read(url)

                    if (image == null) {
                        sendFeedback(player, "無効な画像URL、または画像を取得できませんでした。", NamedTextColor.RED)
                        return@Runnable
                    }

                    var width = image.width
                    var height = image.height

                    if (width < 16 || height < 16) {
                        sendFeedback(player, "画像サイズが小さすぎます(16x16以上必要です): ${width}x${height}", NamedTextColor.RED)
                        return@Runnable
                    }

                    if (width > 256 || height > 256) {
                        val ratio = width.toDouble() / height.toDouble()
                        if (width > height) {
                            width = 256
                            height = (256 / ratio).toInt()
                        } else {
                            height = 256
                            width = (256 * ratio).toInt()
                        }

                        val scaledImage = image.getScaledInstance(width, height, Image.SCALE_SMOOTH)
                        val bufferedScaledImage = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
                        val g2d = bufferedScaledImage.createGraphics()
                        g2d.drawImage(scaledImage, 0, 0, null)
                        g2d.dispose()

                        image = bufferedScaledImage
                    }

                    val iconId = iconName.lowercase()
                    val registeredIcon = DynmapManager.registerIcon(iconId, iconName, image)

                    if (registeredIcon != null) {
                        plugin.pinConfig.saveIcon(iconId, iconName, urlString, player.name)
                    }

                    Bukkit.getScheduler().runTask(plugin, Runnable {
                        if (registeredIcon != null) {
                            player.sendMessage(Component.text("アイコン「$iconName」を登録しました！ (${width}x${height})", NamedTextColor.GREEN))
                        } else {
                            player.sendMessage(Component.text("Dynmapへの登録に失敗しました。", NamedTextColor.RED))
                        }
                    })

                } catch (e: Exception) {
                    sendFeedback(player, "エラーが発生しました: ${e.localizedMessage}", NamedTextColor.RED)
                }
            })
            return
        }

        player.sendMessage(Component.text("不明なサブコマンドです。/pin [addicon|deleteicon|create|delete]", NamedTextColor.RED))
    }

    override fun suggest(sourceStack: CommandSourceStack, args: Array<out String>): Collection<String> {
        val player = sourceStack.executor as? Player ?: return emptyList()
        val currentArgSize = args.size
        val firstInput = args.getOrNull(0) ?: ""

        if (currentArgSize <= 1) {
            val subCommands = listOf("addicon", "deleteicon", "create", "delete" , "help")
            return if (firstInput.isEmpty()) subCommands else subCommands.filter { it.startsWith(firstInput, ignoreCase = true) }
        }

        if (currentArgSize == 2) {
            val subCommand = args[0]
            val secondInput = args[1]

            return when {
                subCommand.equals("deleteicon", ignoreCase = true) -> {
                    val yaml = YamlConfiguration.loadConfiguration(File(plugin.dataFolder, "pin.yml"))
                    val myIcons = plugin.pinConfig.getRegisteredIcons().values.filter { data ->
                        if (player.isOp) true else yaml.getString("icons.${data.label.lowercase()}.creator").equals(player.name, ignoreCase = true)
                    }.map { it.label }
                    if (secondInput.isEmpty()) myIcons else myIcons.filter { it.startsWith(secondInput, ignoreCase = true) }
                }
                subCommand.equals("delete", ignoreCase = true) -> {
                    val yaml = YamlConfiguration.loadConfiguration(File(plugin.dataFolder, "pin.yml"))
                    val pinsSection = yaml.getConfigurationSection("pins") ?: return emptyList()
                    val availablePins = pinsSection.getKeys(false).filter { pinKey ->
                        if (player.isOp) true else yaml.getString("pins.$pinKey.creator").equals(player.name, ignoreCase = true)
                    }
                    if (secondInput.isEmpty()) availablePins else availablePins.filter { it.startsWith(secondInput, ignoreCase = true) }
                }
                subCommand.equals("create", ignoreCase = true) -> {
                    if (secondInput.isEmpty()) listOf("[ピンの名前]") else emptyList()
                }
                else -> if (secondInput.isEmpty()) listOf("[登録名]") else emptyList()
            }
        }

        if (currentArgSize == 3) {
            val subCommand = args[0]
            val thirdInput = args[2]

            return when {
                subCommand.equals("addicon", ignoreCase = true) -> {
                    val defaultUrl = "https://imgur.com/"
                    if (thirdInput.isEmpty() || defaultUrl.startsWith(thirdInput, ignoreCase = true)) listOf(defaultUrl) else emptyList()
                }
                subCommand.equals("create", ignoreCase = true) -> {
                    val availableIcons = plugin.pinConfig.getRegisteredIcons().keys
                    if (thirdInput.isEmpty()) availableIcons else availableIcons.filter { it.startsWith(thirdInput, ignoreCase = true) }
                }
                else -> emptyList()
            }
        }

        return emptyList()
    }

    private fun convertImgurUrl(url: String): String {
        if (url.contains("i.imgur.com") || url.matches(Regex(".*\\.(png|jpg|jpeg|gif)$", RegexOption.IGNORE_CASE))) return url
        if (url.contains("imgur.com")) {
            val pattern = Pattern.compile("imgur\\.com/(?:a/|gallery/)?([a-zA-Z0-9]+)")
            val matcher = pattern.matcher(url)
            if (matcher.find()) return "https://i.imgur.com/${matcher.group(1)}.png"
        }
        return url
    }

    private fun sendFeedback(player: Player, message: String, color: NamedTextColor) {
        Bukkit.getScheduler().runTask(plugin, Runnable { player.sendMessage(Component.text(message, color)) })
    }
}