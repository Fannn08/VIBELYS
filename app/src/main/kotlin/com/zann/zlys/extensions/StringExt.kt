package com.zann.zlys.extensions

inline fun <reified T : Enum<T>> String?.toEnum(defaultValue: T): T =
    if (this == null) defaultValue
    else try {
        enumValueOf<T>(this)
    } catch (e: IllegalArgumentException) {
        defaultValue
    }
