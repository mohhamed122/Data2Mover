package com.example.data2mover

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import java.io.IOException

class MainActivity : AppCompatActivity() {
    private lateinit var statusText: TextView

    private val openAndroidDataFolder =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri == null) {
                statusText.text = "تم إلغاء اختيار مجلد Android/data."
            } else {
                copyAssetToSelectedFolder(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        findViewById<Button>(R.id.deployBtn).setOnClickListener {
            openAndroidDataFolder.launch(
                DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents",
                    "primary:Android/data/com.playmini.miniworld"
                )
            )
        }
    }

    private fun copyAssetToSelectedFolder(uri: Uri) {
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            contentResolver.takePersistableUriPermission(uri, flags)

            var folder = DocumentFile.fromTreeUri(this, uri)
                ?: throw IOException("تعذر فتح مجلد Android/data المحدد.")

            val path = listOf(
                "files",
                "playmini",
                "data",
                "www",
                "http___acchm.miniworldgame.com_4000",
                "67343"
            )
            for (name in path) {
                folder = folder.findFile(name)
                    ?: folder.createDirectory(name)
                    ?: throw IOException("تعذر إنشاء المجلد $name.")
            }

            val fileName = "res.Developer.data2"
            folder.findFile(fileName)?.delete()
            val destination = folder.createFile("application/octet-stream", fileName)
                ?: throw IOException("تعذر إنشاء الملف في مجلد الوجهة.")
            val output = contentResolver.openOutputStream(destination.uri)
                ?: throw IOException("تعذر فتح مجلد الوجهة للكتابة.")

            output.use { stream ->
                assets.open(
                    "data/www/http___acchm.miniworldgame.com_4000/67343/res.Developer.data2"
                ).use { input ->
                    input.copyTo(stream)
                    stream.flush()
                }
            }

            statusText.text = "تم نسخ الأصول بنجاح إلى مجلد Android/data/com.playmini.miniworld."
        } catch (e: SecurityException) {
            statusText.text =
                "فشل النسخ بسبب رفض الإذن. قد تمنع قيود Scoped Storage على Android 13 وما بعده الاختيار المباشر لمجلد Android/data؛ جرّب منح الوصول المطلوب أو ADB أو Shizuku."
        } catch (e: Exception) {
            statusText.text =
                "فشل نسخ الملف: ${e.localizedMessage ?: "خطأ غير معروف"}\n" +
                    "قد تمنع قيود Scoped Storage على Android 13 وما بعده الاختيار المباشر لمجلد Android/data؛ جرّب ADB أو Shizuku."
        }
    }
}
