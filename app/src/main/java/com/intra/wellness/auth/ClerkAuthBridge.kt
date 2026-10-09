package com.intra.wellness.auth

import android.content.Context
import android.net.Uri
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.clerk.api.Clerk
import com.clerk.api.network.serialization.ClerkResult
import com.clerk.api.session.GetTokenOptions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Thin Java-callable adapter around Clerk's coroutine-based Android hosted-auth API. */
object ClerkAuthBridge {
    private const val PUBLISHABLE_KEY =
        "pk_test_Z3VpZGluZy1vd2wtMjE4MS5jbGVyay5hY2NvdW50cy5kZXYk"

    interface Callback {
        fun onSessionReady(sessionId: String, supabaseToken: String, clerkSessionToken: String, email: String)
        fun onFailure(message: String)
    }

    interface TokenCallback {
        fun onTokenReady(supabaseToken: String)
        fun onFailure(message: String)
    }

    interface EmailCallback {
        fun onEmailReady(email: String)
        fun onFailure(message: String)
    }

    @JvmStatic
    fun initialize(context: Context) {
        Clerk.initialize(context.applicationContext, publishableKey = PUBLISHABLE_KEY)
    }

    @JvmStatic
    fun startHostedAuth(activity: AppCompatActivity, callback: Callback) {
        activity.lifecycleScope.launch {
            try {
                Clerk.isInitialized.first { it }
                when (val result = Clerk.auth.startHostedAuth()) {
                    is ClerkResult.Success -> {
                        when (val tokenResult = Clerk.auth.getToken(GetTokenOptions(template = "supabase"))) {
                            is ClerkResult.Success -> when (val sessionTokenResult = Clerk.auth.getToken(
                                GetTokenOptions(skipCache = true)
                            )) {
                                is ClerkResult.Success -> callback.onSessionReady(
                                    result.value.id,
                                    tokenResult.value,
                                    sessionTokenResult.value,
                                    primaryEmail(Clerk.activeUser).orEmpty(),
                                )
                                is ClerkResult.Failure -> callback.onFailure(
                                    sessionTokenResult.throwable?.localizedMessage
                                        ?: "Clerk could not load your authenticated profile."
                                )
                            }
                            is ClerkResult.Failure -> callback.onFailure(
                                tokenResult.throwable?.localizedMessage
                                    ?: "Clerk could not create the Supabase session token."
                            )
                        }
                    }
                    is ClerkResult.Failure -> callback.onFailure(
                        result.throwable?.localizedMessage ?: "Clerk sign-in did not complete."
                    )
                }
            } catch (error: Throwable) {
                callback.onFailure(error.localizedMessage ?: "Unable to complete Clerk sign-in.")
            }
        }
    }

    /** Fetch a newly minted JWT before authenticated Supabase operations. */
    @JvmStatic
    fun refreshSupabaseToken(activity: FragmentActivity, callback: TokenCallback) {
        activity.lifecycleScope.launch {
            try {
                Clerk.isInitialized.first { it }
                when (val result = Clerk.auth.getToken(
                    GetTokenOptions(template = "supabase", skipCache = true)
                )) {
                    is ClerkResult.Success -> callback.onTokenReady(result.value)
                    is ClerkResult.Failure -> callback.onFailure(
                        result.throwable?.localizedMessage
                            ?: "Clerk could not refresh the Supabase session token."
                    )
                }
            } catch (error: Throwable) {
                callback.onFailure(
                    error.localizedMessage ?: "Unable to refresh the secure session."
                )
            }
        }
    }

    /** Fetch Clerk's own RS256 session JWT for services that verify Clerk JWKS. */
    @JvmStatic
    fun refreshClerkSessionToken(activity: FragmentActivity, callback: TokenCallback) {
        activity.lifecycleScope.launch {
            try {
                Clerk.isInitialized.first { it }
                when (val result = Clerk.auth.getToken(GetTokenOptions(skipCache = true))) {
                    is ClerkResult.Success -> callback.onTokenReady(result.value)
                    is ClerkResult.Failure -> callback.onFailure(
                        result.throwable?.localizedMessage
                            ?: "Clerk could not refresh the session token."
                    )
                }
            } catch (error: Throwable) {
                callback.onFailure(
                    error.localizedMessage ?: "Unable to refresh the Clerk session."
                )
            }
        }
    }

    /** Read the primary email from Clerk's native signed-in user model. */
    @JvmStatic
    fun getPrimaryEmail(activity: FragmentActivity, callback: EmailCallback) {
        activity.lifecycleScope.launch {
            try {
                Clerk.isInitialized.first { it }
                val email = primaryEmail(Clerk.activeUser)
                if (email.isNullOrBlank()) {
                    callback.onFailure("Clerk has no email address for this account.")
                } else {
                    callback.onEmailReady(email)
                }
            } catch (error: Throwable) {
                callback.onFailure(error.localizedMessage ?: "Could not load the account email.")
            }
        }
    }

    private fun primaryEmail(user: com.clerk.api.user.User?): String? {
        val addresses = user?.emailAddresses.orEmpty()
        val primaryId = user?.primaryEmailAddressId
        return addresses.firstOrNull { it.id == primaryId }?.emailAddress
            ?: addresses.firstOrNull()?.emailAddress
    }

    /** Forward a native callback URI when the activity is relaunched for a deep link. */
    @JvmStatic
    fun handleCallback(activity: AppCompatActivity, uri: Uri) {
        activity.lifecycleScope.launch {
            try {
                Clerk.isInitialized.first { it }
                Clerk.auth.handle(uri)
            } catch (_: Throwable) {
                // startHostedAuth reports the actionable failure through its result.
            }
        }
    }
}
