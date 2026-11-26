package com.eastcompany.eastsub.eastMain.yurufuwa

import io.papermc.paper.event.player.AsyncChatEvent
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.plugin.java.JavaPlugin
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonArray

class YurufuwaChatListener(private val plugin: JavaPlugin) : Listener {

    private val httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(3))
        .build()

    // 読み込んだAPIキーを保持する変数
    private val apiKey: String by lazy { loadApiKey() }

    /**
     * plugins/プラグイン名/apikey.txt からキーを読み込む
     */
    private fun loadApiKey(): String {
        val dataFolder = plugin.dataFolder
        if (!dataFolder.exists()) {
            dataFolder.mkdirs()
        }

        val apiKeyFile = File(dataFolder, "apikey.txt")

        if (!apiKeyFile.exists()) {
            apiKeyFile.createNewFile()
            plugin.logger.severe("apikey.txt が見つかりません。ファイルを生成しました。Gemini APIキーを記入してください。")
            return ""
        }

        val key = apiKeyFile.readText().trim()
        if (key.isEmpty()) {
            plugin.logger.warning("apikey.txt が空です。Gemini APIキーを入力してください。")
        }
        return key
    }

    @EventHandler
    fun onChat(event: AsyncChatEvent) {
        val player = event.player

        // 1. ミュートチェック
        if (VoteManager.mutedPlayers.contains(player.uniqueId)) {
            if (apiKey.isEmpty()) return

            // 2. ComponentからStringに安全に変換（これが「元のメッセージ」になります）
            val originalMessageString = PlainTextComponentSerializer.plainText().serialize(event.message())

            // 3. Gemini APIでメッセージをゆるくする
            val yurufuwaMessage = translateToYurufuwa(originalMessageString)

            // 4. ホバーイベント（カーソル合わせ）付きのComponentを作成
            val processedComponent = Component.text(yurufuwaMessage)
                .hoverEvent(
                    net.kyori.adventure.text.event.HoverEvent.showText(
                        Component.text("【元のチャット】\n")
                            .color(NamedTextColor.GRAY)
                            .append(Component.text(originalMessageString).color(NamedTextColor.WHITE))
                    )
                )
            event.message(processedComponent)
            return
        }
    }

    /**
     * Gemini APIを呼び出してテキストを「ゆるく」する関数
     */
    private fun translateToYurufuwa(text: String): String {
        val safeText = text.replace("\"", "'")

        val prompt = """
        以下のテキストを不快感を感じない元気な形にしてください
        余計な解説文は一切出力せず、翻訳後のテキストのみを返してください。
        「、」「。」などの区切りを使用しないでください
        
        テキスト: "$safeText"
        """.trimIndent()

        // 正しいURL構成（1.5 を追加、末尾のキーは削除）
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest:generateContent"

        val jsonPayload = JsonObject().apply {
            val contentsArray = JsonArray().apply {
                add(JsonObject().apply {
                    val partsArray = JsonArray().apply {
                        add(JsonObject().apply {
                            addProperty("text", prompt)
                        })
                    }
                    add("parts", partsArray)
                })
            }
            add("contents", contentsArray)
        }

        return try {
            val request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Content-Type", "application/json")
                .header("X-goog-api-key", apiKey) // キーはヘッダーで送るのが正しい構成です
                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload.toString()))
                .build()

            val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())

            if (response.statusCode() == 200) {
                val jsonResponse = JsonParser.parseString(response.body()).asJsonObject
                val candidates = jsonResponse.getAsJsonArray("candidates")
                val content = candidates[0].asJsonObject.getAsJsonObject("content")
                val parts = content.getAsJsonArray("parts")
                parts[0].asJsonObject.get("text").asString.trim()
            } else {
                plugin.logger.severe("[Yurufuwa] Gemini API Error!")
                plugin.logger.severe("Status Code: ${response.statusCode()}")
                plugin.logger.severe("Response Body: ${response.body()}")

                "$text (APIエラー: ${response.statusCode()})"
            }
        } catch (e: Exception) {
            plugin.logger.severe("[Yurufuwa] 通信中に例外が発生しました。")
            e.printStackTrace()
            "$text (通信エラー)"
        }
    }
}