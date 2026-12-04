package com.example.data.billing

import android.app.Activity
import android.webkit.WebView
import com.payu.base.models.ErrorResponse
import com.payu.base.models.PayUPaymentParams
import com.payu.checkoutpro.PayUCheckoutPro
import com.payu.checkoutpro.utils.PayUCheckoutProConstants
import com.payu.ui.model.listeners.PayUCheckoutProListener
import com.payu.ui.model.listeners.PayUHashGenerationListener

/**
 * Debug-only CheckoutPro adapter. The authenticated backend must issue the
 * session and validate every requested hash against its stored order.
 * No client-side salt, entitlement writes, or production mode.
 */
internal class PayuSandboxCheckout {
    internal data class Session(
        val transactionId: String,
        val merchantKey: String,
        val firstName: String,
        val email: String,
        val phone: String,
        val userCredential: String,
        val successUrl: String,
        val failureUrl: String,
        val staticHashes: HashMap<String, Any?> = hashMapOf()
    )

    internal data class HashRequest(
        val transactionId: String,
        val name: String,
        val data: String,
        val type: String?,
        val postSalt: String?
    )

    internal interface Backend {
        // Implement using an authenticated, order-scoped HTTPS request.
        // Return null on any rejected or unverified request.
        fun requestHash(request: HashRequest, complete: (String?) -> Unit)
    }

    internal enum class Outcome {
        CHECKOUT_REPORTED_SUCCESS, CHECKOUT_REPORTED_FAILURE, CANCELLED,
        SDK_ERROR, HASH_UNAVAILABLE
    }

    fun open(activity: Activity, session: Session, backend: Backend, onOutcome: (Outcome) -> Unit) {
        require(session.transactionId.matches(Regex("LSA[A-Za-z0-9]{1,22}")))
        require(session.merchantKey.isNotBlank())
        require(session.successUrl.startsWith("https://") && session.failureUrl.startsWith("https://"))
        val params = PayUPaymentParams.Builder()
            .setAmount("299.00")
            .setIsProduction(false)
            .setKey(session.merchantKey)
            .setProductInfo("LSA Annual Premium")
            .setTransactionId(session.transactionId)
            .setFirstName(session.firstName)
            .setEmail(session.email)
            .setPhone(session.phone)
            .setUserCredential(session.userCredential)
            .setSurl(session.successUrl)
            .setFurl(session.failureUrl)
            .setAdditionalParams(session.staticHashes)
            .build()

        PayUCheckoutPro.open(activity, params, object : PayUCheckoutProListener {
            override fun onPaymentSuccess(response: Any) {
                // A callback is NOT proof of payment. Never grant access here.
                onOutcome(Outcome.CHECKOUT_REPORTED_SUCCESS)
            }
            override fun onPaymentFailure(response: Any) {
                onOutcome(Outcome.CHECKOUT_REPORTED_FAILURE)
            }
            override fun onPaymentCancel(isTxnInitiated: Boolean) {
                onOutcome(Outcome.CANCELLED)
            }
            override fun onError(errorResponse: ErrorResponse) {
                onOutcome(Outcome.SDK_ERROR)
            }
            override fun setWebViewProperties(webView: WebView?, bank: Any?) = Unit
            override fun generateHash(
                map: HashMap<String, String?>,
                hashGenerationListener: PayUHashGenerationListener
            ) {
                val name = map[PayUCheckoutProConstants.CP_HASH_NAME]
                val data = map[PayUCheckoutProConstants.CP_HASH_STRING]
                if (name.isNullOrBlank() || data.isNullOrBlank()) {
                    onOutcome(Outcome.HASH_UNAVAILABLE)
                    return
                }
                backend.requestHash(HashRequest(session.transactionId, name, data,
                    map[PayUCheckoutProConstants.CP_HASH_TYPE], map[PayUCheckoutProConstants.CP_POST_SALT])) { hash ->
                    activity.runOnUiThread {
                        if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                        if (hash.isNullOrBlank()) onOutcome(Outcome.HASH_UNAVAILABLE)
                        else hashGenerationListener.onHashGenerated(hashMapOf<String, String?>(name to hash))
                    }
                }
            }
        })
    }
}
