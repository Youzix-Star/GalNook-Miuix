package top.youzix.gal.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

/**
 * 扫描用户选中的目录，按文件名猜引擎与启动入口。
 *
 * 判断依据（都是各引擎的入口文件名）：
 * Kirikiri：data.xp3 / *.xp3；ONScripter：nscript.dat、nscript.txt、0.txt、*.nsa；
 * Tyrano：tyrano 目录或 *.tjs；Artemis：*.pfs、*.arg；Android：只有一个 apk；
 * Ren'Py：game 目录里有 *.rpa / *.rpyc，或直接出现 *.rpa / *.rpy；
 * 其余含 *.exe 的按 Windows PC 游戏处理。
 */
class LocalScanner(private val context: Context) {

    fun scan(treeUri: Uri): List<ScanCandidate> {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
        val out = mutableListOf<ScanCandidate>()
        root.listFiles().forEach { child ->
            if (!child.isDirectory) return@forEach
            val engine = detect(child) ?: return@forEach
            out += ScanCandidate(
                title = child.name.orEmpty().ifBlank { "未命名" },
                path = child.uri.toString(),
                engine = engine,
            )
        }
        return out.sortedBy { it.title }
    }

    private fun detect(dir: DocumentFile): String? {
        val names = runCatching { dir.listFiles().map { it.name.orEmpty().lowercase() } }.getOrDefault(emptyList())
        if (names.isEmpty()) return null
        if (names.any { it.equals("data.xp3") || it.endsWith(".xp3") }) return "Kirikiri"
        if (names.any { it == "nscript.dat" || it == "nscript.txt" || it == "0.txt" || it.endsWith(".nsa") }) return "ONScripter"
        if (names.any { it == "tyrano" } || names.any { it.endsWith(".tjs") }) return "Tyrano"
        if (names.any { it.endsWith(".pfs") || it.endsWith(".arg") }) return "Artemis"
        // Ren'Py：入口在 game/ 子目录里，常见 *.rpa 归档与 *.rpyc 脚本。
        if (names.any { it.endsWith(".rpa") || it.endsWith(".rpyc") || it.endsWith(".rpy") }) return "Ren'Py"
        if (names.contains("game")) {
            val inner = runCatching {
                dir.listFiles().firstOrNull { it.isDirectory && it.name.equals("game", true) }
                    ?.listFiles()?.map { it.name.orEmpty().lowercase() }
            }.getOrNull().orEmpty()
            if (inner.any { it.endsWith(".rpa") || it.endsWith(".rpyc") || it.endsWith(".rpy") }) return "Ren'Py"
        }
        if (names.size == 1 && names[0].endsWith(".apk")) return "Android"
        if (names.any { it.endsWith(".exe") }) return "PC"
        return null
    }
}
