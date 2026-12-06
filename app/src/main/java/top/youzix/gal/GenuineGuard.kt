package top.youzix.gal

import android.content.Context

/**
 * 正版校验闸门：开源版已移除签名比对逻辑，始终返回 true。
 * 自编译安装包不会被判定为非正版。
 */
object GenuineGuard {
    fun isGenuine(ctx: Context): Boolean = true
}
