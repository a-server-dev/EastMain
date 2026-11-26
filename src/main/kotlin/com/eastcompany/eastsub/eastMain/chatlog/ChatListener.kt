
package com.eastcompany.eastsub.eastMain.chatlog

import com.eastcompany.eastsub.eastMain.EastMain
import io.papermc.paper.event.player.AsyncChatEvent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class ChatListener(private val plugin: EastMain) : Listener {

    companion object {
        private val TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm:ss")

        private val DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd")

        private val FULL_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

        private val TELL_COMMANDS = setOf(
            "tell",
            "msg",
            "w",
            "whisper",
            "message",
            "pm"
        )

        private val REPLY_COMMANDS = setOf(
            "reply",
            "r"
        )
    }

    // 最後にログへ記録した日付
    private var lastLoggedDate: String = ""

    // ファイル書き込みの排他制御
    private val logLock = Any()

    /**
     * 通常チャットを記録
     */
    @EventHandler
    fun onPlayerChat(event: AsyncChatEvent) {

        val playerName = event.player.name

        val message = PlainTextComponentSerializer
            .plainText()
            .serialize(event.message())

        writeLog(
            "[CHAT] $playerName: $message"
        )
    }

    /**
     * 個人チャットコマンドを記録
     *
     * 対応:
     * /tell
     * /msg
     * /w
     * /whisper
     * /message
     * /pm
     * /reply
     * /r
     */
    @EventHandler
    fun onPlayerCommand(event: PlayerCommandPreprocessEvent) {

        val playerName = event.player.name

        val command = event.message
            .removePrefix("/")
            .trim()

        if (command.isEmpty()) return

        // コマンドを分割
        val args = command.split(Regex("\\s+"), limit = 3)

        if (args.isEmpty()) return

        // minecraft:tell などの名前空間にも対応
        val commandName = args[0]
            .substringAfterLast(":")
            .lowercase(Locale.ROOT)

        // /tell <player> <message>
        if (commandName in TELL_COMMANDS) {

            if (args.size < 3) return

            val target = args[1]
            val message = args[2]

            writeLog(
                "[TELL] $playerName -> $target: $message"
            )

            return
        }

        // /reply <message>
        if (commandName in REPLY_COMMANDS) {

            if (args.size < 2) return

            val message = command.substringAfter(
                args[0],
                ""
            ).trim()

            if (message.isEmpty()) return

            writeLog(
                "[TELL] $playerName -> (reply): $message"
            )
        }
    }

    /**
     * ログファイルへの書き込み
     */
    private fun writeLog(message: String) {

        synchronized(logLock) {

            try {

                val logDir = File(plugin.dataFolder, "log")

                if (!logDir.exists() && !logDir.mkdirs()) {
                    plugin.logger.severe(
                        "ログディレクトリを作成できませんでした。"
                    )
                    return
                }

                val logFile = File(logDir, "last.txt")

                val now = LocalDateTime.now()

                val currentDate = now.format(DATE_FORMAT)
                val currentTime = now.format(TIME_FORMAT)

                // ファイル新規作成時
                val isNewFile = !logFile.exists()

                PrintWriter(
                    FileWriter(logFile, true)
                ).use { out ->

                    // 新規ファイル、または日付変更時
                    if (isNewFile || lastLoggedDate != currentDate) {

                        val fullTimestamp =
                            now.format(FULL_DATE_FORMAT)

                        out.println()
                        out.println(
                            "=== LOG STARTED AT $fullTimestamp ==="
                        )

                        lastLoggedDate = currentDate
                    }

                    // 時刻付きログ
                    out.println("[$currentTime] $message")
                }

            } catch (e: Exception) {

                plugin.logger.severe(
                    "ログファイルへの書き込みに失敗しました: ${e.message}"
                )

                e.printStackTrace()
            }
        }
    }
}
