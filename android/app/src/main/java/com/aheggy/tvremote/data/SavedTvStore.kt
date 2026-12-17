package com.aheggy.tvremote.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aheggy.tvremote.tv.SavedTv
import com.aheggy.tvremote.tv.TvBrand
import com.aheggy.tvremote.tv.isSameTvAs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// One DataStore file for the whole app, on the phone only.
private val Context.dataStore by preferencesDataStore(name = "saved_tvs")
private val TVS = stringPreferencesKey("tvs")

// Saves the list of TVs as JSON. Pairing keys are encrypted with KeyVault first.
class SavedTvStore(private val context: Context) {
    private val vault = KeyVault()

    suspend fun all(): List<SavedTv> = withContext(Dispatchers.IO) {
        fromJson(context.dataStore.data.first()[TVS])
    }

    // The TV the user used most recently, to open on start.
    suspend fun lastUsed(): SavedTv? = all().maxByOrNull { it.lastUsedAt }

    suspend fun findByIp(ip: String): SavedTv? = all().firstOrNull { it.ipAddress == ip }

    // The unique ID stays the same when the IP changes, so this finds a TV even after it moved.
    suspend fun findByUniqueId(id: String): SavedTv? =
        if (id.isBlank()) null else all().firstOrNull { it.uniqueId == id }

    // Adds the TV, or replaces the saved copy of the same TV.
    suspend fun save(tv: SavedTv) = withContext(Dispatchers.IO) {
        context.dataStore.edit { prefs ->
            val others = fromJson(prefs[TVS]).filterNot { it.isSameTvAs(tv) }
            prefs[TVS] = toJson(others + tv)
        }
    }

    // Forgets the TV, and its pairing key with it.
    suspend fun delete(tv: SavedTv) = withContext(Dispatchers.IO) {
        context.dataStore.edit { prefs ->
            prefs[TVS] = toJson(fromJson(prefs[TVS]).filterNot { it.isSameTvAs(tv) })
        }
    }

    private fun toJson(tvs: List<SavedTv>): String {
        val array = JSONArray()
        for (tv in tvs) {
            array.put(
                JSONObject()
                    .put("name", tv.name)
                    .put("brand", tv.brand.name)
                    .put("ip", tv.ipAddress)
                    .put("uniqueId", tv.uniqueId)
                    .put("lastUsedAt", tv.lastUsedAt)
                    .put("mac", tv.macAddress)
                    // Never saved as plain text.
                    .put("pairingKeyEncrypted", tv.pairingKey?.let { vault.encrypt(it) } ?: JSONObject.NULL)
            )
        }
        return array.toString()
    }

    private fun fromJson(text: String?): List<SavedTv> {
        if (text.isNullOrBlank()) return emptyList()
        val array = JSONArray(text)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.getJSONObject(i)
            val brand = runCatching { TvBrand.valueOf(o.getString("brand")) }.getOrNull() ?: return@mapNotNull null
            SavedTv(
                name = o.optString("name"),
                ipAddress = o.getString("ip"),
                uniqueId = o.optString("uniqueId"),
                pairingKey = if (o.isNull("pairingKeyEncrypted")) null else vault.decrypt(o.getString("pairingKeyEncrypted")),
                lastUsedAt = o.optLong("lastUsedAt"),
                brand = brand,
                macAddress = o.optString("mac"),     // older saves have none: empty
            )
        }
    }
}
