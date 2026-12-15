package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val auth = Firebase.auth
    val user = auth.currentUser

    val providerInfo = JSONArray().apply {
        user?.providerData?.forEach { provider ->
            put(JSONObject().apply {
                put("providerId", provider.providerId)
                put("displayName", provider.displayName ?: JSONObject.NULL)
                put("email", provider.email ?: JSONObject.NULL)
                put("photoUrl", provider.photoUrl?.toString() ?: JSONObject.NULL)
            })
        }
    }

    val errInfo = JSONObject().apply {
        put("error", exception.message ?: exception.toString())
        put("operationType", operationType.value)
        put("path", path ?: JSONObject.NULL)
        put("authInfo", JSONObject().apply {
            put("userId", user?.uid ?: JSONObject.NULL)
            put("email", user?.email ?: JSONObject.NULL)
            put("emailVerified", user?.isEmailVerified ?: false)
            put("isAnonymous", user?.isAnonymous ?: false)
            put("tenantId", user?.tenantId ?: JSONObject.NULL)
            put("providerInfo", providerInfo)
        })
    }

    val jsonString = errInfo.toString()
    Log.e("FirestoreError", jsonString, exception)
    return jsonString
}
