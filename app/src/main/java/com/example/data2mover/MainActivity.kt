package com.example.data2mover

import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import java.io.IOException

class MainActivity : AppCompatActivity() {
    private lateinit var statusText: TextView
    private lateinit var sourceText: TextView
    private lateinit var packageSpinner: Spinner
    private lateinit var idSpinner: Spinner
    private var selectedSourceUri: Uri? = null
    private var selectedDestinationUri: Uri? = null

    private val chooseSource =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) {
                statusText.text = "تم إلغاء اختيار ملف المصدر."
            } else {
                selectedSourceUri = uri
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                try {
                    contentResolver.takePersistableUriPermission(uri, flags)
                } catch (_: SecurityException) {
                    // Some providers do not support persistent grants.
                }
                val (name, size) = sourceInfo(uri)
                sourceText.text = "الملف المحدد: $name\nالحجم: $size بايت"
                statusText.text = "تم اختيار ملف خارجي. سيتم استخدامه عند النسخ."
            }
        }

    private val chooseDestination =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri == null) {
                statusText.text = "تم إلغاء اختيار مجلد الوجهة."
            } else {
                selectedDestinationUri = uri
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                try {
                    contentResolver.takePersistableUriPermission(uri, flags)
                } catch (e: SecurityException) {
                    statusText.text = "تعذر تثبيت إذن مجلد الوجهة بشكل دائم: ${e.localizedMessage}"
                    return@registerForActivityResult
                }
                statusText.text = "تم اختيار مجلد الوجهة. اضغط زر النسخ/اختيار المجلد مرة أخرى للبدء."
                copyToDestination(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        sourceText = findViewById(R.id.sourceText)
        packageSpinner = findViewById(R.id.packageSpinner)
        idSpinner = findViewById(R.id.idSpinner)
        findViewById<Button>(R.id.chooseSourceBtn).setOnClickListener {
            chooseSource.launch(arrayOf("*/*"))
        }
        findViewById<Button>(R.id.deployBtn).setOnClickListener {
            openDestinationPicker()
        }

        packageSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf("com.playmini.miniworld", "com.miniworldgame.creata.vn")
        )
        idSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf("67343", "67345")
        )
    }

    private fun openDestinationPicker() {
        chooseDestination.launch(
            DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:Android/data"
            )
        )
    }

    private fun sourceInfo(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment ?: "اسم غير معروف"
        var size = -1L
        var cursor: Cursor? = null
        try {
            cursor = contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                val nameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = it.getColumnIndex(OpenableColumns.SIZE)
                if (it.moveToFirst()) {
                    if (nameIndex >= 0) name = it.getString(nameIndex) ?: name
                    if (sizeIndex >= 0 && !it.isNull(sizeIndex)) size = it.getLong(sizeIndex)
                }
            }
        } catch (_: Exception) {
        }
        return name to size
    }

    private fun copyToDestination(treeUri: Uri) {
        try {
            val root = DocumentFile.fromTreeUri(this, treeUri)
                ?: throw IOException("تعذر فتح مجلد Android/data المحدد.")

            val selectedPackage = packageSpinner.selectedItem.toString()
            val selectedId = idSpinner.selectedItem.toString()

            var packageFolder = root.findFile(selectedPackage)
            if (packageFolder == null) {
                for (candidate in listOf(selectedPackage)) {
                    packageFolder = root.findFile(candidate) ?: root.createDirectory(candidate)
                }
            }
            if (packageFolder == null) throw IOException("تعذر إنشاء/فتح حزمة $selectedPackage.")

            val dataRoots = listOf(
                listOf("files", "miniplay", "data", "www", "http___acchm.miniworldgame.com_4000"),
                listOf("files", "playmini", "data", "www", "http___acchm.miniworldgame.com_4000")
            )
            var targetFolder: DocumentFile? = null
            for (rootPath in dataRoots) {
                val candidate = findPath(packageFolder, rootPath + selectedId)
                if (candidate != null) {
                    targetFolder = candidate
                    break
                }
            }
            val target = targetFolder ?: ensurePath(packageFolder, dataRoots[0] + selectedId)
                ?: ensurePath(packageFolder, dataRoots[1] + selectedId)
                ?: throw IOException("تعذر إنشاء سلسلة مجلدات الوجهة.")

            val sourceUri = selectedSourceUri
            val sourceLength: Long
            val input = if (sourceUri != null) {
                val length = contentResolver.openAssetFileDescriptor(sourceUri, "r")?.use {
                    it.length
                } ?: -1L
                sourceLength = length
                contentResolver.openInputStream(sourceUri)
                    ?: throw IOException("تعذر فتح الملف الخارجي المحدد.")
            } else {
                sourceLength = assets.openFd(FALLBACK_ASSET).use { it.length }
                assets.open(FALLBACK_ASSET)
            }

            if (sourceLength == 0L) throw IOException("الملف المصدر فارغ (0 بايت).")

            target.findFile("res.Developer.data2")?.delete()
            val destination = target.createFile("application/octet-stream", "res.Developer.data2")
                ?: throw IOException("تعذر إنشاء res.Developer.data2 في مجلد الوجهة.")
            val output = contentResolver.openOutputStream(destination.uri, "wt")
                ?: throw IOException("تعذر فتح الملف في مجلد Android/data للكتابة.")

            var written = 0L
            input.use { source ->
                output.use { stream ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        stream.write(buffer, 0, count)
                        written += count
                    }
                    stream.flush()
                }
            }

            if (written == 0L) throw IOException("لم تُكتب أي بايتات في الوجهة (0 بايت).")
            if (sourceLength >= 0 && written != sourceLength) {
                throw IOException("عدم تطابق حجم النسخ: المصدر $sourceLength بايت، تم كتابة $written بايت.")
            }
            statusText.text = "تم النسخ بنجاح. تم كتابة $written بايت إلى ${selectedPackage}/${selectedId}/res.Developer.data2."
        } catch (e: SecurityException) {
            statusText.text =
                "فشل النسخ بسبب رفض إذن Android/data. قد يمنع Android 13 وما بعده اختيار هذا المجلد عبر Scoped Storage؛ لا يُعتبر النسخ ناجحًا. جرّب منح الوصول من منتقي النظام أو ADB أو Shizuku."
        } catch (e: IOException) {
            statusText.text = "فشل النسخ: ${e.localizedMessage ?: "خطأ إدخال/إخراج"}"
        } catch (e: Exception) {
            statusText.text =
                "فشل النسخ: ${e.localizedMessage ?: "خطأ غير معروف"}\nقد يمنع Android 13 وما بعده الوصول إلى Android/data؛ جرّب ADB أو Shizuku."
        }
    }

    private fun ensurePath(root: DocumentFile, names: List<String>): DocumentFile? {
        var folder = root
        for (name in names) {
            val next = folder.findFile(name) ?: folder.createDirectory(name)
            if (next == null || !next.isDirectory) return null
            folder = next
        }
        return folder
    }

    private fun findPath(root: DocumentFile, names: List<String>): DocumentFile? {
        var folder = root
        for (name in names) {
            val next = folder.findFile(name) ?: return null
            if (!next.isDirectory) return null
            folder = next
        }
        return folder
    }

    companion object {
        private const val FALLBACK_ASSET =
            "data/www/http___acchm.miniworldgame.com_4000/67343/res.Developer.data2"
    }
}
