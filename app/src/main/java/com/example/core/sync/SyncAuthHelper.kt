package com.example.core.sync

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
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object SyncAuthHelper {
    private const val TAG = "SyncAuthHelper"

    fun currentAuthState(): SyncAuthState {
        val user = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        } ?: return SyncAuthState.SignedOut
        return SyncAuthState.SignedIn(
            uid = user.uid,
            displayName = user.displayName.orEmpty().ifBlank { user.email.orEmpty().substringBefore('@') },
            email = user.email.orEmpty(),
        )
    }

    private fun resolveDefaultWebClientId(context: Context): String = runCatching {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName,
        )
        if (resId != 0) context.getString(resId) else ""
    }.getOrNull().orEmpty()

    suspend fun attemptAutoSignIn(context: Context): SyncAuthState? {
        val activity = context.findActivity() ?: return null
        val existing = Firebase.auth.currentUser
        if (existing != null) {
            return currentAuthState()
        }
        val webClientId = resolveDefaultWebClientId(context)
        if (webClientId.isBlank()) return null

        return try {
            val credentialManager = CredentialManager.create(activity)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(activity, request)
            val cred = result.credential
            if (cred is CustomCredential &&
                cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                Firebase.auth.signInWithCredential(firebaseCred).await()
                currentAuthState()
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            null
        } catch (_: GetCredentialCancellationException) {
            null
        } catch (e: Exception) {
            Log.w(TAG, "Silent auto sign-in unavailable: ${e.javaClass.simpleName}")
            null
        }
    }

    suspend fun signInWithGoogle(context: Context): Result<SyncAuthState> {
        val activity = context.findActivity()
            ?: return Result.failure(IllegalStateException("Не удалось найти экран для входа"))
        val webClientId = resolveDefaultWebClientId(context)
        if (webClientId.isBlank()) {
            return Result.failure(IllegalStateException("Вход Google не настроен (missing client id)"))
        }

        return try {
            val credentialManager = CredentialManager.create(activity)
            val signInOption = GetSignInWithGoogleOption.Builder(webClientId)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val result = credentialManager.getCredential(activity, request)
            val cred = result.credential
            if (cred is CustomCredential &&
                cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                Firebase.auth.signInWithCredential(firebaseCred).await()
                Result.success(currentAuthState())
            } else {
                Result.failure(IllegalStateException("Неверный тип учётных данных Google"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled (check SHA-1 / OAuth config): ${e.message}")
            Result.failure(IllegalStateException("Вход отменён. Выберите аккаунт Google, чтобы продолжить."))
        } catch (e: GetCredentialException) {
            Log.w(TAG, "Credential Manager error: ${e.type} ${e.message}")
            Result.failure(IllegalStateException("Не удалось выполнить вход через Google: ${e.message ?: e.type}"))
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected sign-in error", e)
            Result.failure(e)
        }
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            runCatching {
                Firebase.auth.signOut()
            }
            runCatching {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            }
        }
    }
}
