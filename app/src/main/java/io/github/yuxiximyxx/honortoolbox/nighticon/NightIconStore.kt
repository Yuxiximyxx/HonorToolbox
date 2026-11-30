package io.github.yuxiximyxx.honortoolbox.nighticon

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import java.io.File

/**
 * 设置侧把图标日夜切换的配置与图标 zip 写进落盘通道
 * /sdcard/Download/HonorToolbox/nighticon/（经 MediaStore，
 * 普通应用对公共 Download 的合规写路径）。与工具箱其他落盘
 * 通道同口径：写前删尽本安装拥有的同名候选再写一份，写后
 * 回读校验；读侧（桌面进程）认正本与副本、取最新。
 * 候选删不掉时（多为异主存量文件）改对最新的一份原地覆写，
 * 避免 insert 被系统改名成谁都不认的扩展名感知副本；
 * 校验一律对实际写到的 Uri 回读，不再按名重查候选。
 * 本类异常一律 Log.e 留痕（tag NightIconStore），不再静默吞。
 */
object NightIconStore {

    private const val TAG = "NightIconStore"

    private val FILES_URI: Uri = MediaStore.Files.getContentUri("external")

    private data class OwnFile(val uri: Uri, val modifiedSec: Long)

    private fun ownCandidates(context: Context, name: String): List<OwnFile> {
        val pattern = NightIconConfig.namePattern(name)
        val cr = context.contentResolver
        val out = ArrayList<OwnFile>()
        try {
            cr.query(
                FILES_URI,
                arrayOf(
                    MediaStore.MediaColumns._ID,
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.DATE_MODIFIED,
                ),
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
                arrayOf(NightIconConfig.REL_DIR + "/%"),
                null,
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val relIdx = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val modIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                while (cursor.moveToNext()) {
                    val rel = cursor.getString(relIdx) ?: continue
                    val display = cursor.getString(nameIdx) ?: continue
                    if (rel.trim('/') != NightIconConfig.REL_DIR) continue
                    if (!pattern.matches(display)) continue
                    out.add(
                        OwnFile(
                            ContentUris.withAppendedId(FILES_URI, cursor.getLong(idIdx)),
                            if (modIdx >= 0) cursor.getLong(modIdx) else 0L,
                        )
                    )
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "ownCandidates", t)
        }
        return out
    }

    private fun deleteCandidates(context: Context, name: String) {
        val cr = context.contentResolver
        for (own in ownCandidates(context, name)) {
            try {
                cr.delete(own.uri, null, null)
            } catch (t: Throwable) {
                Log.e(TAG, "deleteCandidates", t)
            }
        }
    }

    private fun insertAndWrite(context: Context, name: String, write: (java.io.OutputStream) -> Unit): Uri? {
        val cr = context.contentResolver
        val uri = try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.RELATIVE_PATH, NightIconConfig.REL_DIR + "/")
            }
            cr.insert(FILES_URI, values)
        } catch (t: Throwable) {
            Log.e(TAG, "insertAndWrite/insert", t)
            null
        } ?: return null
        return try {
            cr.openOutputStream(uri, "wt")?.use { write(it) } ?: return null
            uri
        } catch (t: Throwable) {
            Log.e(TAG, "insertAndWrite/write", t)
            null
        }
    }

    /**
     * 写入一份落盘文件，返回实际写到的 Uri（失败返回 null）：
     * 先删尽同名候选；仍有候选删不掉时改对最新的一份原地
     * 覆写（覆写也失败才退回 insert）；候选已清空时 insert 新写。
     */
    private fun writeNew(context: Context, name: String, write: (java.io.OutputStream) -> Unit): Uri? {
        deleteCandidates(context, name)
        val survivor = ownCandidates(context, name).maxByOrNull { it.modifiedSec }
        if (survivor != null) {
            try {
                val out = context.contentResolver.openOutputStream(survivor.uri, "wt")
                    ?: throw java.io.IOException("openOutputStream 返回 null")
                out.use { write(it) }
                return survivor.uri
            } catch (t: Throwable) {
                Log.e(TAG, "overwriteExisting", t)
            }
        }
        return insertAndWrite(context, name, write)
    }

    /** 把本地文件下发为落盘目录里的同名文件；对写到的 Uri 回读、长度一致才算成功。 */
    fun writeFile(context: Context, name: String, src: File): Boolean {
        val uri = writeNew(context, name) { out ->
            src.inputStream().use { it.copyTo(out) }
        } ?: return false
        return try {
            val len = context.contentResolver.openInputStream(uri)
                ?.use { it.readBytes().size.toLong() } ?: return false
            len == src.length()
        } catch (t: Throwable) {
            Log.e(TAG, "writeFile/verify", t)
            false
        }
    }

    fun deleteFile(context: Context, name: String) {
        deleteCandidates(context, name)
    }

    /** 写 config.txt（对写到的 Uri 回读、内容一致才算成功）。 */
    fun writeConfig(context: Context, state: NightIconConfig.State): Boolean {
        val bytes = NightIconConfig.format(state).toByteArray(Charsets.UTF_8)
        val uri = writeNew(context, NightIconConfig.CONFIG_NAME) { it.write(bytes) } ?: return false
        return try {
            val data = context.contentResolver.openInputStream(uri)
                ?.use { it.readBytes() } ?: return false
            data.contentEquals(bytes)
        } catch (t: Throwable) {
            Log.e(TAG, "writeConfig/verify", t)
            false
        }
    }

    /** 设置侧读当前落盘配置（自有候选里取修改时间最新的一份）。 */
    fun readState(context: Context): NightIconConfig.State? {
        val newest = ownCandidates(context, NightIconConfig.CONFIG_NAME)
            .maxByOrNull { it.modifiedSec } ?: return null
        return try {
            val text = context.contentResolver.openInputStream(newest.uri)
                ?.use { it.readBytes().toString(Charsets.UTF_8) } ?: return null
            NightIconConfig.parse(text)
        } catch (t: Throwable) {
            Log.e(TAG, "readState", t)
            null
        }
    }
}
