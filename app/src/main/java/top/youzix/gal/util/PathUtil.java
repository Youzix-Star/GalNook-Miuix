package top.youzix.gal.util;

import okio.Path;

/** okio 3.11 的 Kotlin 便捷 API（String.toPath 等）对跨模块不可见，Java 桥一下。 */
public final class PathUtil {
    private PathUtil() {}

    public static Path path(String absolutePath) {
        return Path.Companion.get(absolutePath);
    }
}
