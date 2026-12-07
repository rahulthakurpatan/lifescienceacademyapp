package com.example.data.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.reminders.StudyReminders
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancel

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
    val expiryMs: Long? = null,
    val verifierReachable: Boolean = false,
    val playStoreConfigured: Boolean = false,
    val statusMessage: String? = null
)

private fun defaultPlaceholderPlans(): List<SubscriptionPlanOffer> = listOf(
    SubscriptionPlanOffer(
        productId = PlayBillingManager.PRODUCT_ID_ANNUAL,
        title = "12-Month Premium Access",
        billingPeriodLabel = "One upfront payment · No auto-renewal",
        formattedPrice = "Play Store pricing",
        badgeText = null,
        productDetails = null,
        offerToken = null
    )
)

class PlayBillingManager(
    context: Context,
    private val uid: String
) : PurchasesUpdatedListener {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val entitlement = AnnualEntitlement(context.applicationContext, uid)
    private val spark = if (com.example.BuildConfig.SPARK_MANUAL_UPI) SparkManualRepository(context.applicationContext, uid) else null
    private val hosted = if (com.example.BuildConfig.PAYU_LINKS) PayuLinksClient(uid) else null
    private val _state = MutableStateFlow(BillingUiState())
    private var verificationInFlight = false
    private var pendingToken: String? = null
    private var pendingHostedRefresh = false
    init {
        scope.launch {
            while (true) {
                val expiry = entitlement.activeExpiry()
                _state.update { it.copy(activePlayProductId = if (expiry != null) PRODUCT_ID_ANNUAL else null, expiryMs = expiry) }
                delay(15000)
            }
        }
    }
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
        if (hosted != null || spark != null) { verifyPurchase(null); return }
        if (billingClient.isReady) {
            querySubscriptionProducts()
            queryActiveSubscriptions()
            return
        }
        verifyPurchase(null)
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
                .setProductId(PRODUCT_ID_ANNUAL)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { billingResult, productDetailsList ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && productDetailsList.isNotEmpty()) {
                val mapped = productDetailsList.mapNotNull { details ->
                    if (details.productId != PRODUCT_ID_ANNUAL) return@mapNotNull null
                    val offer = details.subscriptionOfferDetails?.firstOrNull { offer ->
                        val phases = offer.pricingPhases.pricingPhaseList
                        offer.basePlanId == BASE_PLAN_ANNUAL && offer.offerId == null &&
                            phases.size == 1 && phases[0].billingPeriod == "P1Y" &&
                            phases[0].recurrenceMode == ProductDetails.RecurrenceMode.NON_RECURRING
                    } ?: return@mapNotNull null
                    SubscriptionPlanOffer(details.productId, "12-Month Premium Access",
                        "One upfront payment · No auto-renewal",
                        offer.pricingPhases.pricingPhaseList[0].formattedPrice, null,
                        details, offer.offerToken)
                }
                _state.update {
                    it.copy(
                        plans = mapped.ifEmpty { defaultPlaceholderPlans() },
                        playStoreConfigured = mapped.isNotEmpty(),
                        statusMessage = if (mapped.isEmpty()) "Annual prepaid base plan not available." else null
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        playStoreConfigured = false,
                        statusMessage = "Configure $PRODUCT_ID_ANNUAL / $BASE_PLAN_ANNUAL in Google Play Console."
                    )
                }
            }
        }
    }

    fun queryActiveSubscriptions() {
        if (hosted != null || spark != null) { verifyPurchase(null); return }
        if (!billingClient.isReady) {
            verifyPurchase(null)
            connectAndRefresh()
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        billingClient.queryPurchasesAsync(params) { billingResult, purchasesList ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                processPurchases(purchasesList)
            } else {
                verifyPurchase(null)
            }
        }
    }

    fun launchSubscriptionPurchase(activity: Activity, plan: SubscriptionPlanOffer) {
        if (hosted != null || spark != null) return
        val details = plan.productDetails
        val offerToken = plan.offerToken
        if (!billingClient.isReady || details == null || offerToken == null || !_state.value.verifierReachable || plan.productId != PRODUCT_ID_ANNUAL || com.example.BuildConfig.DEBUG) {
            _state.update {
                it.copy(
                    statusMessage = "Checkout is disabled in debug builds or until the verified annual plan and backend are available."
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
            .setObfuscatedAccountId(accountHash(uid))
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
        val active = purchases.firstOrNull { purchase ->
            purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                PRODUCT_ID_ANNUAL in purchase.products &&
                purchase.accountIdentifiers?.obfuscatedAccountId == accountHash(uid)
        }
        if (purchases.any { it.purchaseState == Purchase.PurchaseState.PENDING && PRODUCT_ID_ANNUAL in it.products }) {
            _state.update { it.copy(statusMessage = "Payment pending. Access begins only after verification.") }
        }
        verifyPurchase(active?.purchaseToken)
    }

    private fun verifyPurchase(token: String?) {
        if (com.example.BuildConfig.DEBUG && spark == null) return
        if (verificationInFlight) {
            if (hosted != null || spark != null) pendingHostedRefresh = true
            else if (token != null) pendingToken = token
            return
        }
        verificationInFlight = true
        scope.launch {
            try {
                val lease = if (hosted != null) {
                    if (hosted.configured) hosted.restore() ?: spark?.lease() else spark?.lease()
                } else if (spark != null) spark.lease() else entitlement.verify(token)
                if (lease == null) entitlement.clear() else entitlement.cache(lease)
                val expiry = entitlement.activeExpiry()
                // Notification classification is a hint only, based on successful server response.
                runCatching { StudyReminders.recordMembership(appContext, uid, lease?.expiry) }
                _state.update { it.copy(verifierReachable = true,
                    activePlayProductId = if (expiry != null) PRODUCT_ID_ANNUAL else null,
                    expiryMs = expiry,
                    statusMessage = if (expiry != null) "Annual access verified." else "No active annual membership found.") }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(verifierReachable = false,
                    statusMessage = "Online verification unavailable. Existing offline access remains valid within its verified period.") }
            } finally {
                verificationInFlight = false
                val queued = pendingToken
                pendingToken = null
                val refresh = pendingHostedRefresh
                pendingHostedRefresh = false
                if (refresh) verifyPurchase(null)
                else if (queued != null && queued != token) verifyPurchase(queued)
            }
        }
    }

    fun clearMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    fun endConnection() {
        scope.cancel()
        billingClient.endConnection()
    }

    companion object {
        private const val TAG = "PlayBillingManager"
        const val PRODUCT_ID_ANNUAL = "lsa_premium_annual"
        const val BASE_PLAN_ANNUAL = "annual-prepaid"
    }
}
