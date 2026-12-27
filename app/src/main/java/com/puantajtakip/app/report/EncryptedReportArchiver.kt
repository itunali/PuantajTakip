package com.puantajtakip.app.report

import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.File

/**
 * Packages monthly CSV and PDF reports into an AES-256 password-protected ZIP archive
 * encrypted with the Manager's Admin PIN.
 */
object EncryptedReportArchiver {

    fun createEncryptedZip(
        targetZipFile: File,
        filesToArchive: List<File>,
        password: CharArray
    ): File {
        require(password.isNotEmpty()) { "Rapor şifreleme parolası boş olamaz." }
        require(filesToArchive.isNotEmpty()) { "Arşivlenecek en az bir dosya gereklidir." }

        targetZipFile.parentFile?.mkdirs()
        if (targetZipFile.exists()) {
            targetZipFile.delete()
        }

        val params = ZipParameters().apply {
            isEncryptFiles = true
            encryptionMethod = EncryptionMethod.AES
            aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
            compressionMethod = CompressionMethod.DEFLATE
            compressionLevel = CompressionLevel.NORMAL
        }

        ZipFile(targetZipFile, password).use { zip ->
            filesToArchive.forEach { file ->
                require(file.exists()) { "Arşivlenecek dosya bulunamadı: ${file.name}" }
                zip.addFile(file, params)
            }
        }

        return targetZipFile
    }
}
