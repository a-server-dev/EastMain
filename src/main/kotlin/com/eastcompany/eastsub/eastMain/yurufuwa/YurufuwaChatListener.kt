package com.eastcompany.eastsub.eastMain.yurufuwa

import io.papermc.paper.event.player.AsyncChatEvent
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.plugin.java.JavaPlugin

// 🔥 新しい公式SDKのインポート
import com.google.assistant.ai.genai.GoogleGenAI
import com.google.assistant.ai.genai.models.GenerateContentResponse
import kotlinx.coroutines.runBlocking

class YurufuwaChatListener(private val plugin: JavaPlugin) : Listener {

    // 1. 環境変数「GEMINI_API_KEY」から取得（または plugin.config.getString("api-key") 等に書き換えてください）
    private val apiKey = System.getenv("GEMINI_API_KEY") ?: "YOUR_API_KEY_HERE"

    // 2. クライアントの初期化
    private val ai = GoogleGenAI(apiKey = apiKey)

    private val systemPrompt = """
        あなたはMinecraftサーバーのチャットフィルターAIです。
        現在、このプレイヤーは暴言などの理由で「ゆるふわペナルティ」を受けています。
        
        【あなたの任務】
        入力された文章がどれだけ怒りに満ちていても、暴言であっても、
        すべて「最高に気が抜ける、ゆるふわで平和で可愛い言葉（〜だよぉ、〜にゃん、〜まったりいこう、など）」に変換してください。
        
        【ルール】
        1. 元の攻撃的なニュアンスを完全に消し去ること。
        2. 変換後の文章のみを出力すること（解説などは一切不要）。
        3. 140文字以内で短く収めること。
    """.trimIndent()

    @EventHandler
    fun onChat(event: AsyncChatEvent) {
        val player = event.player

        // ミュート対象でなければスルー
        if (!VoteManager.mutedPlayers.contains(player.uniqueId)) return

        // Adventure API から文字列を抽出
        val originalMessage = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
            .serialize(event.message())

        player.sendMessage(
            Component.text("⚠️ あなたは現在、ゆるふわ変換ペナルティを受けています。")
                .color(NamedTextColor.GRAY)
        )

        try {
            // 新しいSDKでのリクエスト生成
            val response: GenerateContentResponse = runBlocking {
                ai.models.generateContent(
                    model = "gemini-1.5-flash",
                    prompt = "$systemPrompt\n\nプレイヤーの元の発言: $originalMessage"
                )
            }

            val yurufuwaMessage = response.text?.trim()

            if (!yurufuwaMessage.isNullOrEmpty()) {
                // チャットを書き換え
                event.message(Component.text(yurufuwaMessage))
            }
        } catch (e: Exception) {
            plugin.logger.severe("Gemini APIでのエラーが発生しました: ${e.message}")
            event.message(Component.text("にゃーん（頭がぽんぽんで言葉が出ないよぉ）"))
        }
    }
}