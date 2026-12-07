package com.gowthaman.workout.data

import platform.Foundation.NSUserDefaults

/**
 * [KeyValueStore] over `NSUserDefaults`.
 *
 * The standard defaults rather than a named suite. The Android store names its file
 * because an existing install already has settings in it and renaming would silently reset
 * them; iOS has no such history to keep faith with, and a suite would be one more name to
 * get right for no benefit. The keys themselves are the shared ones in [Prefs], so a
 * device's settings mean the same thing on both platforms.
 *
 * The missing-key problem is the only thing here that needs care. `integerForKey:` answers
 * 0 for a key that was never written, `boolForKey:` answers false, and both are plausible
 * settings -- so a store that returned them would quietly hand back zero where the caller
 * asked for a fallback of 8. Every typed read therefore asks whether the key exists at all
 * first, which is what `objectForKey:` is for.
 */
class UserDefaultsStore(
    private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults,
) : KeyValueStore {

    override fun getString(key: String, fallback: String?): String? =
        defaults.stringForKey(key) ?: fallback

    override fun getInt(key: String, fallback: Int): Int =
        if (has(key)) defaults.integerForKey(key).toInt() else fallback

    override fun getBoolean(key: String, fallback: Boolean): Boolean =
        if (has(key)) defaults.boolForKey(key) else fallback

    override fun getFloat(key: String, fallback: Float): Float =
        if (has(key)) defaults.floatForKey(key) else fallback

    /**
     * Buffers the whole group, then writes it.
     *
     * `NSUserDefaults` has no editor and no commit, so the batching the port asks for is
     * done here: the block fills a map and nothing reaches the defaults until it has
     * finished. A block that throws half way therefore writes nothing at all, which is the
     * same bargain SharedPreferences makes by never reaching `apply()` -- and it is the
     * point of batching, because "the unit changed but the increment did not" is a state
     * nothing explains afterwards.
     *
     * No `synchronize()`. It has been deprecated for years and the system flushes on its
     * own; calling it would only block for no gain.
     */
    override fun write(block: (KeyValueStore.Writer) -> Unit) {
        val pending = mutableMapOf<String, Any?>()
        block(object : KeyValueStore.Writer {
            override fun putString(key: String, value: String?) { pending[key] = value }
            override fun putInt(key: String, value: Int) { pending[key] = value }
            override fun putBoolean(key: String, value: Boolean) { pending[key] = value }
            override fun putFloat(key: String, value: Float) { pending[key] = value }
        })

        pending.forEach { (key, value) ->
            when (value) {
                // A null string removes the key, which is what SharedPreferences does with
                // the same call. Storing NSNull instead would leave a key that exists and
                // reads as nothing, and the fallback would stop working.
                null -> defaults.removeObjectForKey(key)
                is String -> defaults.setObject(value, forKey = key)
                is Int -> defaults.setInteger(value.toLong(), forKey = key)
                is Boolean -> defaults.setBool(value, forKey = key)
                is Float -> defaults.setFloat(value, forKey = key)
                // Unreachable: Writer has four methods and they are all above. Left as a
                // compile-time reminder rather than a silent no-op if a fifth is added.
                else -> error("unsupported setting type for '$key'")
            }
        }
    }

    private fun has(key: String): Boolean = defaults.objectForKey(key) != null
}
