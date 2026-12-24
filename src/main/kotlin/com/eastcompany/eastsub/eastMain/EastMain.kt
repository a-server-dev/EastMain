package com.eastcompany.eastsub.eastMain

import com.eastcompany.eastsub.eastMain.marker.DynmapManager
import com.eastcompany.eastsub.eastMain.marker.PinCommand
import com.eastcompany.eastsub.eastMain.marker.PinConfig
import com.eastcompany.eastsub.eastMain.marker.PinInteractListener
import com.eastcompany.eastsub.eastMain.scale.ScaleCommand
import com.eastcompany.eastsub.eastMain.item.CantUseItemListener
import com.eastcompany.eastsub.eastMain.scale.ScaleItemListener
import com.eastcompany.eastsub.eastMain.scale.WorldGuardScaleGuard
import com.eastcompany.eastsub.eastMain.yurufuwa.VoteManager
import com.eastcompany.eastsub.eastMain.yurufuwa.YurufuwaChatListener
import com.eastcompany.eastsub.eastMain.yurufuwa.YurufuwaCommand
import io.papermc.paper.command.brigadier.Commands
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents
import org.bukkit.plugin.java.JavaPlugin

class EastMain : JavaPlugin() {

    lateinit var pinConfig: PinConfig
        private set

    override fun onLoad() {
        WorldGuardScaleGuard.registerFlag(logger)
    }

    override fun onEnable() {
        val manager = this.lifecycleManager

        // コマンド登録のタイミング（LifecycleEvents.COMMANDS）で処理を実行
        manager.registerEventHandler(LifecycleEvents.COMMANDS) { event ->
            val commands: Commands = event.registrar()

            // コマンドの登録。別名（エイリアス）などもここで同時に設定可能
            commands.register(
                "scale",                             // メインコマンド名
                "プレイヤーのサイズを変更します",      // エイリアス（省略可能）
                ScaleCommand()                       // 先ほど作ったクラスのインスタンス
            )
        }

        server.pluginManager.registerEvents(ScaleItemListener(), this)

        server.pluginManager.registerEvents(CantUseItemListener(), this)

        pinConfig = PinConfig(this)
        DynmapManager.init(this, pinConfig)

        // 🔥 【追加】右クリック検知リスナーをサーバーに登録
        server.pluginManager.registerEvents(PinInteractListener(this), this)

        manager.registerEventHandler(LifecycleEvents.COMMANDS) { event ->
            val commands: Commands = event.registrar()
            commands.register(
                "pin",
                "Dynmapのカスタムアイコンやピンを管理します",
                listOf("mappin"),
                PinCommand(this)
            )
        }

        val yurufuwaCommand = YurufuwaCommand(this)

        manager.registerEventHandler(LifecycleEvents.COMMANDS) { event ->
            val commands = event.registrar()

            // Brigadierツリーを登録
            yurufuwaCommand.register(commands)
        }

        server.pluginManager.registerEvents(YurufuwaChatListener(this), this)
    }

    override fun onDisable() {
        VoteManager.currentSession = null
        VoteManager.mutedPlayers.clear()
    }
}
