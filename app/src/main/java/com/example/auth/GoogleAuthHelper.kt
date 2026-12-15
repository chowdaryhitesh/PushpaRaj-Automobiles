package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Silent automatic Google Sign-In for returning users (single credential option).
 * Fails silently when no previously authorized account exists so the user can tap the button.
 */
suspend fun attemptAutoSignIn(
    activity: Activity,
    onSignedIn: (FirebaseUser) -> Unit
) {
    val webClientId = activity.getString(R.string.default_web_client_id)
    val googleIdOption = GetGoogleIdOption.Builder()
        .setServerClientId(webClientId)
        .setFilterByAuthorizedAccounts(true)
        .setAutoSelectEnabled(true)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    try {
        val result = CredentialManager.create(activity).getCredential(activity, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleToken.idToken, null)
            val authResult = Firebase.auth.signInWithCredential(firebaseCred).await()
            authResult.user?.let(onSignedIn)
        }
    } catch (_: NoCredentialException) {
        // Expected on first launch or after explicit sign-out
    } catch (e: GetCredentialCancellationException) {
        Log.w("Auth", "Auto sign-in dismissed by user", e)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("Auth", "Silent auto sign-in unavailable: ${e.message}")
    }
}

/**
 * Interactive "Sign in with Google" flow using Credential Manager (single credential option).
 */
suspend fun onGoogleSignInClicked(
    activity: Activity,
    onSignedIn: (FirebaseUser) -> Unit,
    onCancelled: () -> Unit,
    onError: (String) -> Unit
) {
    val webClientId = activity.getString(R.string.default_web_client_id)
    val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    try {
        val result = CredentialManager.create(activity).getCredential(activity, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleToken.idToken, null)
            val authResult = Firebase.auth.signInWithCredential(firebaseCred).await()
            val user = authResult.user
            if (user != null) {
                onSignedIn(user)
            } else {
                onError("Google Sign-In completed but no Firebase user was returned.")
            }
        } else {
            onError("Unexpected credential type received from Google Sign-In.")
        }
    } catch (e: GetCredentialCancellationException) {
        Log.w("Auth", "Google Sign-In cancelled by user", e)
        onCancelled()
    } catch (e: GetCredentialException) {
        Log.e("Auth", "Credential Manager error during Google Sign-In", e)
        onError(e.errorMessage?.toString() ?: e.message ?: "Google Sign-In failed. Please try again.")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("Auth", "Firebase Google Sign-In failed", e)
        onError(e.message ?: "Sign-in failed. Check your internet connection and try again.")
    }
}

/**
 * Signs out of both Credential Manager (preventing immediate re-login loops) and Firebase Auth.
 */
suspend fun signOutGoogle(context: Context) {
    withContext(NonCancellable) {
        runCatching {
            CredentialManager.create(context.applicationContext)
                .clearCredentialState(ClearCredentialStateRequest())
        }.onFailure { err ->
            Log.w("Auth", "Could not clear Credential Manager state: ${err.message}")
        }
        Firebase.auth.signOut()
    }
}
