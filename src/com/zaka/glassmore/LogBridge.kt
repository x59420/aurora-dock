package com.zaka.glassmore

/** 设置页读日志的窄接口。 */
internal interface LogBridge {
    fun read(): String
    fun export(): String?
    fun export(text: String): String?
    fun clear()
}
