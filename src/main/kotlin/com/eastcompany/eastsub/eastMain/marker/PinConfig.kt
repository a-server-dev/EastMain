package com.eastcompany.eastsub.eastMain.marker

import com.eastcompany.eastsub.eastMain.EastMain
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import java.io.File
import java.io.IOException

class PinConfig(private val plugin: EastMain) {

    private val configFile = File(plugin.dataFolder, "pin.yml")
    private lateinit var config: YamlConfiguration

    init {
        load()
    }

    // pin.yml の読み込み（存在しなければ新しく作成）
    fun load() {
        if (!plugin.dataFolder.exists()) {
            plugin.dataFolder.mkdirs()
        }

        if (!configFile.exists()) {
            try {
                configFile.createNewFile()
            } catch (e: IOException) {
                plugin.logger.severe("pin.yml の作成に失敗しました: ${e.message}")
            }
        }

        config = YamlConfiguration.loadConfiguration(configFile)
    }

    // データの保存
    private fun save() {
        try {
            config.save(configFile)
        } catch (e: IOException) {
            plugin.logger.severe("pin.yml の保存に失敗しました: ${e.message}")
        }
    }

    /**
     * アイコンの情報を yml に保存する
     */
    fun saveIcon(id: String, label: String, url: String, creator: String) {
        config.set("icons.$id.label", label)
        config.set("icons.$id.url", url)
        config.set("icons.$id.creator", creator)
        config.set("icons.$id.registered_at", System.currentTimeMillis())
        save()
    }

    /**
     * 登録されているすべてのアイコンIDとURLのマップを取得する（再起動時の復元用）
     */
    fun getRegisteredIcons(): Map<String, IconData> {
        val iconMap = mutableMapOf<String, IconData>()
        val section = config.getConfigurationSection("icons") ?: return iconMap

        for (id in section.getKeys(false)) {
            val label = section.getString("$id.label") ?: id
            val url = section.getString("$id.url") ?: continue
            iconMap[id] = IconData(label, url)
        }
        return iconMap
    }

    // PinConfig クラス内に追加してください

    /**
     * 指定されたアイコンIDのデータを yml から完全に削除する
     */
    fun deleteIcon(id: String): Boolean {
        val targetPath = "icons.$id"
        if (config.contains(targetPath)) {
            config.set(targetPath, null) // nullを設定すると、そのセクションごと消去されます
            save()
            return true
        }
        return false
    }
    // PinConfig クラス内に追加してください

    /**
     * 作成されたピン（テキストディスプレイ＋マーカー）の情報を保存する
     */
    // PinConfig.kt の savePin メソッドを以下に差し替え
    fun savePin(pinName: String, iconId: String, creator: String, world: String, x: Double, y: Double, z: Double, displayUuid: String, interactionUuid: String) {
        val path = "pins.$pinName"
        config.set("$path.icon", iconId)
        config.set("$path.creator", creator)
        config.set("$path.registered_at", System.currentTimeMillis())
        config.set("$path.location.world", world)
        config.set("$path.location.x", x)
        config.set("$path.location.y", y)
        config.set("$path.location.z", z)
        config.set("$path.entity_uuid", displayUuid)        // TextDisplayのUUID
        config.set("$path.interaction_uuid", interactionUuid) // InteractionのUUID
        save()
    }

    /**
     * 登録されているすべてのピン情報を取得する（再起動時の読み込み等用）
     */
    fun getPinsSection(): ConfigurationSection? {
        return config.getConfigurationSection("pins")
    }

    fun deletePin(pinName: String): Boolean {
        val path = "pins.$pinName"
        if (config.contains(path)) {
            config.set(path, null) // セクションごと消去
            save()
            return true
        }
        return false
    }
}

// 読み込み時の一時的なデータ保持用データクラス
data class IconData(val label: String, val url: String)