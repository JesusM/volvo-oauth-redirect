package com.jesusm.volcontroller.data

import platform.Foundation.NSUserDefaults

/** Stores values in the app's NSUserDefaults. TODO: move tokens to the Keychain. */
class UserDefaultsStore(private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults) : KeyValueStore {
    override fun get(key: String): String? = defaults.stringForKey(key)
    override fun put(key: String, value: String) = defaults.setObject(value, forKey = key)
    override fun remove(key: String) = defaults.removeObjectForKey(key)
}
