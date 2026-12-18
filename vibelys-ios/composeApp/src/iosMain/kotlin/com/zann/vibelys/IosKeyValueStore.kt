package com.zann.vibelys

import platform.Foundation.NSUserDefaults

/** The phone's own small storage (UserDefaults): the playlists live here. */
class IosKeyValueStore : KeyValueStore {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun get(key: String): String? = defaults.stringForKey(key)

    override fun put(key: String, value: String) {
        defaults.setObject(value, forKey = key)
    }
}
