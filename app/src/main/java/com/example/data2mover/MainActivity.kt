package com.example.data2mover

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class MainActivity : AppCompatActivity() {
    private lateinit var statusText: TextView

    private val openDocument =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) {
                statusText.text = "تم إلغاء اختيار الملف."
            } else {
                copySelectedFile(uri)
            }
        }

    private val requestWritePermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                openDocument.launch(arrayOf("*/*"))
            } else {
                statusText.text = "تم رفض إذن الكتابة للتخزين. تحتاج إلى منح الإذن للنسخ على إصدارات Android القديمة."
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        findViewById<Button>(R.id.deployBtn).setOnClickListener {
            chooseFile()
        }
    }

    private fun chooseFile() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
            val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
            if (ContextCompat.checkSelfPermission(this, permission)
                == android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                openDocument.launch(arrayOf("*/*"))
            } else {
                requestWritePermission.launch(permission)
            }
        } else {
            openDocument.launch(arrayOf("*/*"))
        }
    }

    private fun copySelectedFile(uri: android.net.Uri) {
        val target = File(
            "/storage/emulated/0/Android/data/com.playmini.miniworld/files/playmini/" +
                "data/www/http___acchm.miniworldgame.com_4000/67343/res.Developer.data2"
        )

        try {
            val parent = target.parentFile
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                statusText.text = "تعذر إنشاء مجلدات الوجهة."
                return
            }

            contentResolver.openInputStream(uri).use { input ->
                if (input == null) {
                    statusText.text = "تعذر فتح الملف المحدد."
                    return
                }
                FileOutputStream(target).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }

            statusText.text = "تم نسخ الملف بنجاح إلى:\n${target.absolutePath}"
        } catch (e: SecurityException) {
            statusText.text =
                "فشل النسخ بسبب رفض النظام للصلاحية أو قيود Scoped Storage على Android 11 وما بعده. " +
                    "قد يكون الكتابة المباشرة إلى مجلد Android/data محظورة؛ جرّب إذن الوصول إلى جميع الملفات، " +
                    "ADB، أو أداة Shizuku حسب إعداد جهازك."
        } catch (e: IOException) {
            statusText.text =
                "فشل النسخ: ${e.localizedMessage ?: "خطأ إدخال/إخراج غير معروف"}\n" +
                    "قد تعيق قيود Scoped Storage على Android 11 وما بعده الوصول إلى Android/data؛ " +
                    "جرّب ADB أو Shizuku."
        } catch (e: Exception) {
            statusText.text =
                "فشل النسخ: ${e.localizedMessage ?: "خطأ غير معروف"}\n" +
                    "قد تعيق قيود Android 11+ الوصول إلى Android/data؛ جرّب ADB أو Shizuku."
        }
    }
}
