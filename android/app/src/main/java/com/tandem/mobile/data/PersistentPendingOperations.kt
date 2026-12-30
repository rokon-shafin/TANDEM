package com.tandem.mobile.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/** Local retry receipts contain action digests and operation IDs only. */
fun persistentPendingOperations(context: Context): PendingOperations {
    val prefs = context.applicationContext.getSharedPreferences(
        "tandem_pending_operations", Context.MODE_PRIVATE
    )
    val gson = Gson()
    val type = object : TypeToken<Map<String, PendingOperations.Pending>>() {}.type
    return PendingOperations(
        read = {
            val raw = prefs.getString("entries", null)
            if (raw == null) emptyMap() else gson.fromJson<Map<String, PendingOperations.Pending>>(raw, type)
        },
        write = { entries ->
            check(prefs.edit().putString("entries", gson.toJson(entries)).commit()) {
                "Could not persist pending operation."
            }
        }
    )
}
