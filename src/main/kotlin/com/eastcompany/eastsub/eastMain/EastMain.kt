package com.eastcompany.eastsub.eastMain

import com.eastcompany.eastsub.eastMain.chatlog.ChatListener
import com.eastcompany.eastsub.eastMain.chatlog.LogArchiver
import com.eastcompany.eastsub.eastMain.lag.LagCheckCommand
import com.eastcompany.eastsub.eastMain.marker.DynmapManager
import com.eastcompany.eastsub.eastMain.marker.PinCommand
import com.eastcompany.eastsub.eastMain.marker.PinConfig
import com.eastcompany.eastsub.eastMain.marker.PinInteractListener
import com.eastcompany.eastsub.eastMain.scale.ScaleCommand
import com.eastcompany.eastsub.eastMain.item.CantUseItemListener
import com.eastcompany.eastsub.eastMain.scale.ScaleItemListener
import com.eastcompany.eastsub.eastMain.scale.WorldGuardScaleGuard
import com.eastcompany.eastsub.eastMain.shulker.BoltHook
import com.eastcompany.eastsub.eastMain.shulker.ShulkerPickupListener
import com.eastcompany.eastsub.eastMain.wiki.PlugWikiClient
import com.eastcompany.eastsub.eastMain.yurufuwa.VoteManager
import com.eastcompany.eastsub.eastMain.yurufuwa.YurufuwaChatListener
import com.eastcompany.eastsub.eastMain.yurufuwa.YurufuwaCommand
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents
import net.coreprotect.CoreProtect
import net.coreprotect.CoreProtectAPI
import org.bukkit.plugin.java.JavaPlugin

class EastMain : JavaPlugin() {

    lateinit var pinConfig: PinConfig
        private set

    // 取得したAPIを保持（未導入時は null）
    private var coreProtectAPI: CoreProtectAPI? = null
    private var boltHook: BoltHook? = null

    // Wiki（PlugWiki）への送信。PlugWiki が無いサーバーでは何もしない
    private var wiki: PlugWikiClient? = null

    override fun onLoad() {
        WorldGuardScaleGuard.registerFlag(logger)
    }

    override fun onEnable() {
        saveDefaultConfig()

        setupManagers()
        registerListeners()
        registerCommands()

        // jar の wiki/ にある説明ページを Wiki に送る
        wiki = PlugWikiClient(this, config.getString("wiki-root", "EastMain")).also {
            it.publishResources()
        }
    }

    override fun onDisable() {
        VoteManager.currentSession = null
        VoteManager.mutedPlayers.clear()

        LogArchiver(dataFolder, logger).archive()

        wiki?.close()
    }

    private fun setupManagers() {
        pinConfig = PinConfig(this)
        DynmapManager.init(this, pinConfig)

        // CoreProtect
        coreProtectAPI = checkCoreProtect()
        if (coreProtectAPI != null) {
            logger.info("CoreProtect API を検出しました。破壊ログ付きでシュルカー回収を有効化します。")
        } else {
            logger.warning("CoreProtect が未導入、またはAPIが無効です。ログ記録なし（回収機能のみ）で動作します。")
        }

        // Bolt
        boltHook = checkBolt()
        if (boltHook != null) {
            logger.info("Bolt を検出しました。シュルカー回収時に保護を解除します。")
        } else {
            logger.warning("Bolt が未導入、またはAPIが無効です。保護の確認・解除は行いません。")
        }
    }

    private fun registerListeners() {
        val pm = server.pluginManager

        pm.registerEvents(ChatListener(this), this)
        pm.registerEvents(ScaleItemListener(), this)
        pm.registerEvents(CantUseItemListener(), this)
        pm.registerEvents(PinInteractListener(this), this)
        pm.registerEvents(YurufuwaChatListener(this), this)
        pm.registerEvents(ShulkerPickupListener(coreProtectAPI, boltHook), this)
    }

    private fun registerCommands() {
        val yurufuwaCommand = YurufuwaCommand(this)

        this.lifecycleManager.registerEventHandler(LifecycleEvents.COMMANDS) { event ->
            val commands = event.registrar()

            commands.register(
                "scale",
                "プレイヤーのサイズを変更します",
                ScaleCommand()
            )

            commands.register(
                "pin",
                "Dynmapのカスタムアイコンやピンを管理します",
                listOf("mappin"),
                PinCommand(this)
            )

            commands.register(
                "lagcheck",
                "ラグ調査用：周辺やワールド全体のモブ数を表示します",
                listOf("lc"),
                LagCheckCommand()
            )

            yurufuwaCommand.register(commands)
        }
    }

    private fun checkCoreProtect(): CoreProtectAPI? {
        val plugin = server.pluginManager.getPlugin("CoreProtect") ?: return null
        if (plugin !is CoreProtect) return null
        val api = plugin.api ?: return null
        if (!api.isEnabled || api.APIVersion() < 11) return null
        return api
    }

    /**
     * Bolt が有効なときだけ BoltHook を生成する。
     * 未導入時は BoltHook 自体がロードされないので安全。
     */
    private fun checkBolt(): BoltHook? {
        if (!server.pluginManager.isPluginEnabled("Bolt")) return null
        return try {
            BoltHook.create()
        } catch (e: Throwable) {
            logger.warning("Bolt API の初期化に失敗しました: ${e.message}")
            null
        }
    }
}