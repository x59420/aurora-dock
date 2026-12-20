package com.hoverbar.app

/** 设置页读日志的窄接口。 */
internal interface LogBridge {
    fun read(): String
    /** 宿主最近活动时刻（Provider 判活戳/日志文件 mtime 取新），无则 0。 */
    fun lastHostActivityMs(): Long
    fun export(): String?
    fun export(text: String): String?
    fun clear()
}
