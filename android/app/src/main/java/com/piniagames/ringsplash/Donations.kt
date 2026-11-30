package com.piniagames.ringsplash

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import org.json.JSONArray
import org.json.JSONObject

/**
 * Optional donations: three one-time products set up in Play Console (Monetize > Products >
 * In-app products) with exactly these IDs. Each donation is consumed right away, so a player can
 * donate again and nothing is unlocked. Results go back to the page as
 * window.ringSplashDonation("thanks" | "pending" | "cancelled" | "unavailable" | "error").
 */
class Donations(context: Context, private val toPage: (String) -> Unit) : PurchasesUpdatedListener {

    companion object {
        val PRODUCT_IDS = listOf("donation_small", "donation_medium", "donation_large")
    }

    private val details = mutableMapOf<String, ProductDetails>()

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    init {
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode != BillingClient.BillingResponseCode.OK) return
                loadProducts()
                finishLeftovers()
            }
            override fun onBillingServiceDisconnected() {}
        })
    }

    private fun loadProducts() {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(PRODUCT_IDS.map {
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(it)
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build()
            })
            .build()
        client.queryProductDetailsAsync(params) { result, found ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) return@queryProductDetailsAsync
            synchronized(details) { found.productDetailsList.forEach { details[it.productId] = it } }
            toPage("window.ringSplashProducts && window.ringSplashProducts(${MainActivity.js(productsJson())})")
        }
    }

    /** Price list for the page, in the player's own currency, smallest first. */
    fun productsJson(): String {
        val out = JSONArray()
        synchronized(details) {
            for (id in PRODUCT_IDS) {
                val d = details[id] ?: continue
                val price = d.oneTimePurchaseOfferDetails?.formattedPrice ?: continue
                out.put(JSONObject().put("id", id).put("price", price))
            }
        }
        return out.toString()
    }

    fun buy(activity: Activity, productId: String) {
        val d = synchronized(details) { details[productId] }
        if (d == null || !client.isReady) { status("unavailable"); return }
        val flow = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(
                BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build()
            ))
            .build()
        val r = client.launchBillingFlow(activity, flow)
        if (r.responseCode != BillingClient.BillingResponseCode.OK) status("error")
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases?.forEach { handle(it, tell = true) }
            BillingClient.BillingResponseCode.USER_CANCELED -> status("cancelled")
            else -> status("error")
        }
    }

    /** Donations that finished while the app was closed (or were pending) still need consuming. */
    private fun finishLeftovers() {
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        client.queryPurchasesAsync(params) { result, list ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) list.forEach { handle(it, tell = false) }
        }
    }

    private fun handle(p: Purchase, tell: Boolean) {
        when (p.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> {
                // Consuming also acknowledges it; without this Google refunds it after 3 days.
                client.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { r, _ ->
                    if (tell) status(if (r.responseCode == BillingClient.BillingResponseCode.OK) "thanks" else "error")
                }
            }
            Purchase.PurchaseState.PENDING -> if (tell) status("pending")
            else -> {}
        }
    }

    private fun status(s: String) = toPage("window.ringSplashDonation && window.ringSplashDonation('$s')")

    fun close() = client.endConnection()
}
