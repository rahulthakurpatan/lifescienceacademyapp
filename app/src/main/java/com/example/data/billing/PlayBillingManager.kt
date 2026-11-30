package com.example.data.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SubscriptionPlanOffer(
    val productId: String,
    val title: String,
    val billingPeriodLabel: String,
    val formattedPrice: String,
    val badgeText: String?,
    val productDetails: ProductDetails?,
    val offerToken: String?
)

data class BillingUiState(
    val isConnected: Boolean = false,
    val isLoading: Boolean = false,
    val plans: List<SubscriptionPlanOffer> = defaultPlaceholderPlans(),
    val activePlayProductId: String? = null,
    val playStoreConfigured: Boolean = false,
    val statusMessage: String? = null
)

private fun defaultPlaceholderPlans(): List<SubscriptionPlanOffer> = listOf(
    SubscriptionPlanOffer(
        productId = PlayBillingManager.PRODUCT_ID_YEARLY,
        title = "Yearly Pro Scholar",
        billingPeriodLabel = "Billed annually · Best value",
        formattedPrice = "Play Store pricing",
        badgeText = "SAVE 40%",
        productDetails = null,
        offerToken = null
    ),
    SubscriptionPlanOffer(
        productId = PlayBillingManager.PRODUCT_ID_MONTHLY,
        title = "Monthly Pro Scholar",
        billingPeriodLabel = "Billed monthly · Cancel anytime",
        formattedPrice = "Play Store pricing",
        badgeText = null,
        productDetails = null,
        offerToken = null
    )
)

class PlayBillingManager(
    context: Context,
    private val onEntitlementVerified: (isPro: Boolean, productId: String?) -> Unit
) : PurchasesUpdatedListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(BillingUiState())
    val state: StateFlow<BillingUiState> = _state.asStateFlow()

    private val billingClient: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build()
        )
        .build()

    fun connectAndRefresh() {
        if (billingClient.isReady) {
            querySubscriptionProducts()
            queryActiveSubscriptions()
            return
        }
        _state.update { it.copy(isLoading = true, statusMessage = null) }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    _state.update { it.copy(isConnected = true, isLoading = false) }
                    querySubscriptionProducts()
                    queryActiveSubscriptions()
                } else {
                    Log.w(TAG, "Billing setup unavailable: ${billingResult.debugMessage}")
                    _state.update {
                        it.copy(
                            isConnected = false,
                            isLoading = false,
                            playStoreConfigured = false,
                            statusMessage = "Google Play Billing unavailable in this environment (${billingResult.responseCode})."
                        )
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                _state.update { it.copy(isConnected = false) }
            }
        })
    }

    fun querySubscriptionProducts() {
        if (!billingClient.isReady) return
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_ID_YEARLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_ID_MONTHLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { billingResult, productDetailsList ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && productDetailsList.isNotEmpty()) {
                val mapped = productDetailsList.sortedByDescending { it.productId == PRODUCT_ID_YEARLY }
                    .map { details ->
                        val offer = details.subscriptionOfferDetails?.firstOrNull()
                        val pricingPhase = offer?.pricingPhases?.pricingPhaseList?.lastOrNull()
                        val isYearly = details.productId == PRODUCT_ID_YEARLY
                        SubscriptionPlanOffer(
                            productId = details.productId,
                            title = if (isYearly) "Yearly Pro Scholar" else "Monthly Pro Scholar",
                            billingPeriodLabel = if (isYearly) "Billed annually via Google Play" else "Billed monthly via Google Play",
                            formattedPrice = pricingPhase?.formattedPrice ?: "See Play Store",
                            badgeText = if (isYearly) "BEST VALUE" else null,
                            productDetails = details,
                            offerToken = offer?.offerToken
                        )
                    }
                _state.update {
                    it.copy(
                        plans = mapped,
                        playStoreConfigured = true,
                        statusMessage = null
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        playStoreConfigured = false,
                        statusMessage = "Publish subscription IDs ($PRODUCT_ID_MONTHLY, $PRODUCT_ID_YEARLY) in Google Play Console to activate live checkout."
                    )
                }
            }
        }
    }

    fun queryActiveSubscriptions() {
        if (!billingClient.isReady) {
            connectAndRefresh()
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        billingClient.queryPurchasesAsync(params) { billingResult, purchasesList ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                processPurchases(purchasesList)
            }
        }
    }

    fun launchSubscriptionPurchase(activity: Activity, plan: SubscriptionPlanOffer) {
        val details = plan.productDetails
        val offerToken = plan.offerToken
        if (!billingClient.isReady || details == null || offerToken == null) {
            _state.update {
                it.copy(
                    statusMessage = "Configure product '${plan.productId}' in Google Play Console and install via Play Internal Testing to complete live checkout."
                )
            }
            return
        }
        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offerToken)
            .build()
        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParams))
            .build()
        val result = billingClient.launchBillingFlow(activity, billingFlowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _state.update {
                it.copy(statusMessage = "Could not open Google Play checkout: ${result.debugMessage}")
            }
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (!purchases.isNullOrEmpty()) {
                    processPurchases(purchases)
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _state.update { it.copy(statusMessage = "Google Play checkout cancelled.") }
            }
            else -> {
                _state.update {
                    it.copy(statusMessage = "Purchase failed (${billingResult.responseCode}): ${billingResult.debugMessage}")
                }
            }
        }
    }

    private fun processPurchases(purchases: List<Purchase>) {
        val activeSub = purchases.firstOrNull { purchase ->
            purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                purchase.products.any { it == PRODUCT_ID_MONTHLY || it == PRODUCT_ID_YEARLY }
        }
        if (activeSub != null) {
            val productId = activeSub.products.firstOrNull()
            if (!activeSub.isAcknowledged) {
                val ackParams = AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(activeSub.purchaseToken)
                    .build()
                billingClient.acknowledgePurchase(ackParams) { ackResult ->
                    if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        notifyEntitlement(true, productId)
                    } else {
                        Log.w(TAG, "Purchase acknowledgment failed: ${ackResult.debugMessage}")
                    }
                }
            } else {
                notifyEntitlement(true, productId)
            }
        } else {
            _state.update { it.copy(activePlayProductId = null) }
        }
    }

    private fun notifyEntitlement(isPro: Boolean, productId: String?) {
        scope.launch {
            _state.update {
                it.copy(
                    activePlayProductId = productId,
                    statusMessage = if (isPro) "Pro subscription active via Google Play." else null
                )
            }
            onEntitlementVerified(isPro, productId)
        }
    }

    fun clearMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    fun endConnection() {
        if (billingClient.isReady) {
            billingClient.endConnection()
        }
    }

    companion object {
        private const val TAG = "PlayBillingManager"
        const val PRODUCT_ID_MONTHLY = "lsa_pro_monthly"
        const val PRODUCT_ID_YEARLY = "lsa_pro_yearly"
    }
}
