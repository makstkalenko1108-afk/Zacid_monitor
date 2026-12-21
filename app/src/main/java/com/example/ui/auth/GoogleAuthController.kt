package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.data.firebase.UserRoleKind
import com.example.ui.theme.RadarAmber
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.Normalizer

object AdminIdentityGuard {
    const val MAIN_ADMIN_NICKNAME = "узшник"

    private val homoglyphMap: Map<Char, Char> = mapOf(
        'y' to 'у', 'u' to 'у', 'ү' to 'у', 'ў' to 'у',
        '3' to 'з', 'z' to 'з', 'ʒ' to 'з', 'ӟ' to 'з',
        'w' to 'ш', 'щ' to 'ш',
        'h' to 'н', 'n' to 'н', 'п' to 'н', 'ң' to 'н',
        'и' to 'и', 'і' to 'и', 'ї' to 'и', 'й' to 'и', '1' to 'и', '!' to 'и', 'i' to 'и', 'l' to 'и',
        'k' to 'к', 'қ' to 'к', 'к' to 'к',
        'a' to 'а', 'e' to 'е', 'o' to 'о', '0' to 'о', 'p' to 'р', 'c' to 'с', 'x' to 'х'
    )

    fun canonicalizeForSpoofCheck(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFKC).lowercase()
        val sb = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            if (ch.isWhitespace() || ch == '_' || ch == '-' || ch == '.' || ch in '\u200B'..'\u200F' || ch == '\uFEFF') {
                continue
            }
            sb.append(homoglyphMap[ch] ?: ch)
        }
        return sb.toString()
    }

    fun isReservedMainAdminNickname(raw: String): Boolean {
        val canonical = canonicalizeForSpoofCheck(raw)
        if (canonical == MAIN_ADMIN_NICKNAME) return true
        val asciiLower = Normalizer.normalize(raw, Normalizer.Form.NFKC)
            .lowercase()
            .replace(Regex("[^a-zа-яіїєґ0-9]"), "")
        return asciiLower in setOf("uzshnik", "uzshnyk", "uzchnik", "yзшник", "y3шник", "у3шник")
    }
}

data class AuthUserSession(
    val uid: String,
    val email: String?,
    val emailVerified: Boolean,
    val displayName: String?,
    val isSuperadminClaim: Boolean
)

sealed interface AuthSignInResult {
    data class Success(val session: AuthUserSession) : AuthSignInResult
    data object Cancelled : AuthSignInResult
    data object NoCredentials : AuthSignInResult
    data class Failure(val message: String) : AuthSignInResult
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

class GoogleAuthController {

    companion object {
        private const val TAG = "Auth"
    }

    private fun resolveServerClientId(context: Context): String? = runCatching {
        val appCtx = context.applicationContext ?: context
        val resId = appCtx.resources.getIdentifier("default_web_client_id", "string", appCtx.packageName)
        if (resId == 0) {
            Log.e(TAG, "default_web_client_id resource not found (check google-services.json)")
            null
        } else {
            appCtx.getString(resId).takeIf { it.isNotBlank() }
        }
    }.getOrElse { e ->
        Log.e(TAG, "default_web_client_id missing or invalid: ${e.message}")
        null
    }

    private suspend fun FirebaseUser.toSession(): AuthUserSession {
        val superadminClaim = runCatching {
            val tokenResult = getIdToken(false).await()
            (tokenResult.claims["role"] as? String) == "superadmin"
        }.getOrDefault(false)
        return AuthUserSession(
            uid = uid,
            email = email,
            emailVerified = isEmailVerified,
            displayName = displayName,
            isSuperadminClaim = superadminClaim
        )
    }

    fun observeAuthSession(context: Context): Flow<AuthUserSession?> = callbackFlow {
        if (!isFirebaseConfigured(context)) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val auth = Firebase.auth
        val listener = FirebaseAuth.AuthStateListener { fa ->
            val user = fa.currentUser
            if (user == null) {
                trySend(null)
            } else {
                launch {
                    trySend(user.toSession())
                }
            }
        }
        auth.addAuthStateListener(listener)
        val initial = auth.currentUser
        if (initial != null) {
            launch { trySend(initial.toSession()) }
        }
        awaitClose {
            auth.removeAuthStateListener(listener)
        }
    }

    suspend fun attemptAutoSignIn(context: Context): AuthUserSession? {
        if (!isFirebaseConfigured(context)) return null
        Firebase.auth.currentUser?.let { return it.toSession() }
        val activity = context.findActivity() ?: return null
        val serverClientId = resolveServerClientId(context) ?: return null
        return try {
            val credentialManager = CredentialManager.create(activity)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(serverClientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(activity, request)
            val cred = result.credential
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                val authResult = Firebase.auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(googleCred.idToken, null))
                    .await()
                authResult.user?.toSession()
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Auto sign-in skipped (${e.javaClass.simpleName}): ${e.message}")
            null
        }
    }

    suspend fun signInWithGoogle(context: Context): AuthSignInResult {
        getFirebaseConfigurationDiagnostic(context)?.let { reason ->
            Log.e(TAG, "Firebase config diagnostic: $reason")
            return AuthSignInResult.Failure(reason)
        }
        val activity = context.findActivity()
            ?: return AuthSignInResult.Failure("Неможливо відкрити вікно входу без активного екрану")
        val serverClientId = resolveServerClientId(context)
            ?: return AuthSignInResult.Failure("Не знайдено OAuth Web Client ID (default_web_client_id). Перевірте google-services.json та Firebase Console.")
        return try {
            val credentialManager = CredentialManager.create(activity)
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val result = credentialManager.getCredential(activity, request)
            val cred = result.credential
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                val authResult = Firebase.auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(googleCred.idToken, null))
                    .await()
                val user = authResult.user
                    ?: return AuthSignInResult.Failure("Не вдалося завершити вхід Firebase (порожній профіль)")
                AuthSignInResult.Success(user.toSession())
            } else {
                AuthSignInResult.Failure("Невідомий тип облікових даних: ${cred.type}")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google sign-in cancelled (${e.type}): ${e.message}")
            AuthSignInResult.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credentials found (${e.type}): ${e.message}")
            AuthSignInResult.NoCredentials
        } catch (e: GetCredentialException) {
            Log.e(TAG, "CredentialManager error (${e.type}): ${e.message}", e)
            AuthSignInResult.Failure("Помилка Google Credential (${e.type}): ${e.message ?: "перевірте SHA-1 у Firebase Console"}")
        } catch (e: FirebaseAuthException) {
            Log.e(TAG, "FirebaseAuthException (${e.errorCode}): ${e.message}", e)
            AuthSignInResult.Failure("Помилка Firebase Auth (${e.errorCode}): ${e.localizedMessage ?: e.message}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google sign-in failed (${e.javaClass.simpleName}): ${e.message}", e)
            AuthSignInResult.Failure("${e.javaClass.simpleName}: ${e.localizedMessage ?: "Помилка входу через Google"}")
        }
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            runCatching {
                if (isFirebaseConfigured(context)) {
                    Firebase.auth.signOut()
                }
            }
            runCatching {
                CredentialManager.create(context.applicationContext)
                    .clearCredentialState(ClearCredentialStateRequest())
            }
        }
    }
}

@Composable
fun GoogleSignInAccountCard(
    authSession: AuthUserSession?,
    role: UserRoleKind,
    isLoading: Boolean,
    authError: String?,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSuperadmin = role == UserRoleKind.SUPERADMIN
    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            when {
                authSession != null && isSuperadmin -> RadarAmber.copy(alpha = 0.7f)
                authSession != null -> RadarGreen.copy(alpha = 0.5f)
                else -> RadarBorderSubtle
            }
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (authSession != null) Icons.Default.VerifiedUser else Icons.Default.AccountCircle,
                        contentDescription = null,
                        tint = when {
                            isSuperadmin -> RadarAmber
                            authSession != null -> RadarGreen
                            else -> RadarCyan
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = if (authSession != null) {
                                authSession.displayName?.takeIf { it.isNotBlank() } ?: authSession.email ?: "Акаунт Google"
                            } else {
                                "Вхід власника (Google)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (authSession != null) {
                                val emailText = authSession.email ?: authSession.uid.take(10)
                                "$emailText • ${role.labelUk}"
                            } else {
                                "Звичайним глядачам вхід не потрібен"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSuperadmin) RadarAmber else if (authSession != null) RadarGreen else TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!authError.isNullOrBlank()) {
                Text(
                    text = authError,
                    style = MaterialTheme.typography.labelSmall,
                    color = ThreatBallisticRed
                )
            }

            if (authSession == null) {
                Button(
                    onClick = onSignIn,
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RadarCyan,
                        contentColor = RadarDeepBg
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("google_sign_in_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = RadarDeepBg,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Увійти через Google", fontWeight = FontWeight.Bold)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = if (isSuperadmin) RadarAmber.copy(alpha = 0.16f) else RadarGreen.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isSuperadmin) RadarAmber.copy(alpha = 0.55f) else RadarGreen.copy(alpha = 0.45f)
                        )
                    ) {
                        Text(
                            text = "Роль: ${role.labelUk}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSuperadmin) RadarAmber else RadarGreen,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        enabled = !isLoading,
                        border = BorderStroke(1.dp, RadarBorderSubtle),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("google_sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Вийти з акаунта",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Вийти", color = TextSecondary)
                    }
                }
                val clipboard = LocalClipboardManager.current
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "UID: ${authSession.uid}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { clipboard.setText(AnnotatedString(authSession.uid)) },
                        modifier = Modifier.testTag("copy_uid_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Скопіювати UID",
                            tint = RadarCyan,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
