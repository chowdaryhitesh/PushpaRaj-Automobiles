package com.example.data

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseException
import com.google.firebase.firestore.FirebaseFirestoreException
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
    val firestoreException = generateSequence(exception) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    val firebaseException = generateSequence(exception) { it.cause }
        .filterIsInstance<FirebaseException>()
        .firstOrNull()

    val errorType = exception::class.java.simpleName.ifBlank { "Exception" }
    val errorCode = firestoreException?.code?.name
        ?: firebaseException?.let { it::class.java.simpleName }
        ?: "UNKNOWN"

    val errInfo = JSONObject().apply {
        put("operationType", operationType.value)
        put("errorType", errorType)
        put("errorCode", errorCode)
    }

    val jsonString = errInfo.toString()
    if (BuildConfig.DEBUG) {
        val debugPath = path?.take(128).orEmpty()
        val debugMessage = exception.message.orEmpty().take(200)
        Log.e("FirestoreError", "$jsonString | path=$debugPath | detail=$debugMessage")
    } else {
        Log.e("FirestoreError", jsonString)
    }
    return jsonString
}
