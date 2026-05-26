package com.eastcompany.eastsub.eastMain.marker

import com.eastcompany.eastsub.eastMain.EastMain
import org.bukkit.Bukkit
import org.bukkit.Location
import org.dynmap.DynmapCommonAPI
import org.dynmap.DynmapCommonAPIListener
import org.dynmap.markers.MarkerAPI
import org.dynmap.markers.MarkerIcon
import org.dynmap.markers.MarkerSet
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import javax.imageio.ImageIO
import kotlin.collections.iterator

object DynmapManager {

    private var dynmapApi: DynmapCommonAPI? = null
    var markerApi: MarkerAPI? = null
        private set

    var isEnabled: Boolean = false
        private set

    private var pinMarkerSet: MarkerSet? = null

    // EastMain から PinConfig を参照できるように、初期化時に受け取る
    fun init(plugin: EastMain, pinConfig: PinConfig) {
        // 🔒 Dynmapが導入されていない場合は即座に安全に処理を抜ける（エラー防止）
        if (Bukkit.getPluginManager().getPlugin("dynmap") == null) {
            plugin.logger.warning("[EastMain] Dynmapが見つからないため、ピンシステムの連携をスキップします。")
            return
        }

        DynmapCommonAPIListener.register(object : DynmapCommonAPIListener() {
            override fun apiEnabled(api: DynmapCommonAPI) {
                dynmapApi = api
                markerApi = api.markerAPI
                isEnabled = true

                // 🔄 サーバー起動時、pin.yml から「アイコン」と「ピン」を自動復元（非同期）
                Bukkit.getScheduler().runTaskAsynchronously(plugin, Runnable {
                    // 1. カスタムアイコンの再ロード
                    val icons = pinConfig.getRegisteredIcons()
                    if (icons.isNotEmpty()) {
                        plugin.logger.info("[EastMain] pin.yml から ${icons.size} 個のアイコンを再ロード中...")
                        for ((id, data) in icons) {
                            try {
                                val url = URI(data.url).toURL()
                                val image = ImageIO.read(url) ?: continue
                                registerIcon(id, data.label, image)
                            } catch (e: Exception) {
                                plugin.logger.warning("アイコン $id の復元に失敗しました: ${e.message}")
                            }
                        }
                    }

                    // 2. 🔥 【重要追加】設置されたピン（位置マーカー）の再ロード
                    try {
                        val yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
                            File(plugin.dataFolder, "pin.yml")
                        )
                        val pinsSection = yaml.getConfigurationSection("pins")
                        if (pinsSection != null) {
                            val keys = pinsSection.getKeys(false)
                            plugin.logger.info("[EastMain] pin.yml から ${keys.size} 個のピンマーカーを再配置中...")

                            // Dynmapへの描画処理をメインスレッドに安全に戻して同期
                            Bukkit.getScheduler().runTask(plugin, Runnable {
                                for (pinKey in keys) {
                                    val path = "pins.$pinKey"
                                    val worldName = yaml.getString("$path.location.world") ?: continue
                                    val world = Bukkit.getWorld(worldName) ?: continue // ワールドが存在しない場合はスキップ

                                    val x = yaml.getDouble("$path.location.x")
                                    val y = yaml.getDouble("$path.location.y")
                                    val z = yaml.getDouble("$path.location.z")
                                    val iconId = yaml.getString("$path.icon") ?: "building"

                                    val loc = Location(world, x, y, z)
                                    createPinMarker(pinKey, iconId, loc)
                                }
                            })
                        }
                    } catch (e: Exception) {
                        plugin.logger.severe("ピンマーカーの自動復元中にエラーが発生しました: ${e.message}")
                    }

                    plugin.logger.info("[EastMain] Dynmap連携データの再ロードがすべて完了しました。")
                })
            }
        })
    }

    fun registerIcon(id: String, label: String, image: BufferedImage): MarkerIcon? {
        val api = markerApi ?: return null
        api.getMarkerIcon(id)?.deleteIcon()

        val os = ByteArrayOutputStream()
        ImageIO.write(image, "png", os)
        val inputStream = ByteArrayInputStream(os.toByteArray())

        return api.createMarkerIcon(id, label, inputStream)
    }

    fun unregisterIcon(id: String): Boolean {
        val api = markerApi ?: return false
        val icon = api.getMarkerIcon(id) ?: return false

        icon.deleteIcon()
        return true
    }

    fun createPinMarker(pinName: String, iconId: String, loc: Location): Boolean {
        val api = markerApi ?: return false
        val set = api.getMarkerSet("east_pins_set") ?: api.createMarkerSet("east_pins_set", "Pins", null, false) ?: return false

        val markerId = "pin_location_$pinName"
        val label = "<div>$pinName</div>"

        set.findMarker(markerId)?.deleteMarker()

        val icon = api.getMarkerIcon(iconId) ?: api.getMarkerIcon("building")

        set.createMarker(
            markerId, label, true,
            loc.world.name, loc.x, loc.y, loc.z,
            icon, false
        )
        return true
    }

    fun unregisterPinMarker(pinName: String): Boolean {
        val api = markerApi ?: return false
        val set = api.getMarkerSet("east_pins_set") ?: return false
        val markerId = "pin_location_$pinName"
        val marker = set.findMarker(markerId) ?: return false

        marker.deleteMarker()
        return true
    }

    fun registerPlayerHeadIcon(playerName: String): MarkerIcon? {
        val api = markerApi ?: return null
        val iconId = "head_${playerName.lowercase()}"

        val existingIcon = api.getMarkerIcon(iconId)
        if (existingIcon != null) return existingIcon

        return try {
            val urlString = "https://minotar.net/helm/$playerName/32.png"
            val url = URI(urlString).toURL()
            val image = ImageIO.read(url) ?: return null

            registerIcon(iconId, "$playerName's Head", image)
        } catch (e: Exception) {
            Bukkit.getLogger().warning("[EastMain] プレイヤーヘッドの取得に失敗しました: ${e.message}")
            null
        }
    }
}