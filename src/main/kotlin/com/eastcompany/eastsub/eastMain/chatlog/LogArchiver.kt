
package com.eastcompany.eastsub.eastMain.chatlog

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.logging.Logger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LogArchiver(
    private val dataFolder: File,
    private val logger: Logger
) {

    companion object {
        private val FILE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")
    }

    fun archive() {

        val logDir = File(dataFolder, "log")
        val lastLogFile = File(logDir, "last.txt")

        // last.txt が存在しない場合
        if (!lastLogFile.exists()) {
            logger.info(
                "圧縮対象の last.txt が見つかりませんでした。"
            )
            return
        }

        // 空ファイルの場合
        if (lastLogFile.length() == 0L) {
            logger.info(
                "last.txt が空のため圧縮をスキップします。"
            )
            return
        }

        val formattedDate =
            LocalDateTime.now().format(FILE_FORMAT)

        val zipFile = File(
            logDir,
            "$formattedDate.zip"
        )

        try {

            // ZIP圧縮
            compressToZip(
                lastLogFile,
                zipFile,
                formattedDate
            )

            logger.info(
                "ログを正常に圧縮しました: ${zipFile.name}"
            )

            // 圧縮成功後に削除
            deleteLastLog(lastLogFile)

        } catch (e: Exception) {

            // 不完全なZIPを削除
            if (zipFile.exists()) {
                zipFile.delete()
            }

            logger.severe(
                "ログのZIP圧縮中にエラーが発生しました: ${e.message}"
            )

            e.printStackTrace()
        }
    }

    private fun compressToZip(
        sourceFile: File,
        targetZip: File,
        entryName: String
    ) {

        ZipOutputStream(
            FileOutputStream(targetZip)
        ).use { zos ->

            FileInputStream(sourceFile).use { fis ->

                val zipEntry = ZipEntry(
                    "$entryName.txt"
                )

                zos.putNextEntry(zipEntry)

                val buffer = ByteArray(8192)

                while (true) {

                    val length = fis.read(buffer)

                    if (length == -1) break

                    zos.write(buffer, 0, length)
                }

                zos.closeEntry()
            }
        }
    }

    private fun deleteLastLog(file: File) {

        if (file.delete()) {

            logger.info(
                "古い last.txt を削除しました。"
            )

        } else {

            logger.warning(
                "last.txt の削除に失敗しました。"
            )
        }
    }
}
