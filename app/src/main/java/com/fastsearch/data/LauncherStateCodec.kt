package com.fastsearch.data

import com.fastsearch.launcher.LauncherAppKey
import com.fastsearch.launcher.LauncherShortcut
import com.fastsearch.launcher.LauncherState
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** [LauncherState] as JSON text, for [LauncherStateRepository]'s copy on disk. */
internal object LauncherStateCodec {
    fun encode(state: LauncherState): String = JSONObject()
        .put("hidden", JSONArray(state.hidden.map { it.toJson() }))
        .put("labels", JSONArray(state.labels.map { (key, label) -> key.toJson().put("label", label) }))
        .put("shortcuts", JSONArray(state.shortcuts.map { it.toJson() }))
        .toString()

    /** The state in [text], or null when there is none or it can't be read. */
    fun decode(text: String?): LauncherState? {
        if (text.isNullOrEmpty()) return null
        return try {
            val json = JSONObject(text)
            LauncherState(
                hidden = json.getJSONArray("hidden").objects().mapTo(LinkedHashSet()) { it.appKey() },
                labels = json.getJSONArray("labels").objects().associate { it.appKey() to it.getString("label") },
                shortcuts = json.getJSONArray("shortcuts").objects().map { it.shortcut() },
            )
        } catch (_: JSONException) {
            null
        }
    }

    private fun LauncherAppKey.toJson() = JSONObject()
        .put("package", packageName)
        .put("activity", activityName)
        .put("user_serial", userSerial)

    private fun LauncherShortcut.toJson() = JSONObject()
        .put("package", packageName)
        .put("id", id)
        .put("user_serial", userSerial)
        .put("activity", activityName ?: JSONObject.NULL)
        .put("short_label", shortLabel)
        .put("long_label", longLabel ?: JSONObject.NULL)
        .put("enabled", enabled)

    private fun JSONObject.appKey() = LauncherAppKey(getString("package"), getString("activity"), getLong("user_serial"))

    private fun JSONObject.shortcut() = LauncherShortcut(
        packageName = getString("package"),
        id = getString("id"),
        userSerial = getLong("user_serial"),
        activityName = stringOrNull("activity"),
        shortLabel = getString("short_label"),
        longLabel = stringOrNull("long_label"),
        enabled = getBoolean("enabled"),
    )

    private fun JSONObject.stringOrNull(name: String): String? = if (isNull(name)) null else getString(name)

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
}
