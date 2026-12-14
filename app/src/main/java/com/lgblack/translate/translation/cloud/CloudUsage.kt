package com.lgblack.translate.translation.cloud

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.roundToLong

/** Token usage and estimated cost of one gateway request, as reported by the Worker. */
data class CloudUsage(val lines: Int, val inputTokens: Long, val outputTokens: Long, val costUsd: Double?)

/**
 * Accumulated cloud usage on this tablet. Money is stored in nano-USD (1e-9 $) to keep
 * per-request costs of a few thousandths of a cent exact.
 *
 * The Claude API has no endpoint that returns the remaining prepaid balance to an ordinary
 * API key, so the remaining balance is an ESTIMATE: the balance the user entered (as shown in
 * Claude Console) minus the cost reported by the gateway since then.
 */
data class CloudUsageSummary(
    val requests: Long = 0,
    val lines: Long = 0,
    val inputTokens: Long = 0,
    val outputTokens: Long = 0,
    val totalCostNano: Long = 0,
    /** Requests whose cost the gateway could not price (no price configured). */
    val unpricedRequests: Long = 0,
    /** Balance entered by the user, or null if never set. */
    val balanceNano: Long? = null,
    /** [totalCostNano] at the moment the balance was entered. */
    val costAtBalanceNano: Long = 0,
    val balanceSetAtMillis: Long = 0,
) {
    val totalCostUsd: Double get() = totalCostNano / NANO
    val costSinceBalanceUsd: Double get() = (totalCostNano - costAtBalanceNano).coerceAtLeast(0) / NANO
    val estimatedRemainingUsd: Double?
        get() = balanceNano?.let { (it - (totalCostNano - costAtBalanceNano)) / NANO }

    fun plus(u: CloudUsage): CloudUsageSummary = copy(
        requests = requests + 1,
        lines = lines + u.lines,
        inputTokens = inputTokens + u.inputTokens,
        outputTokens = outputTokens + u.outputTokens,
        totalCostNano = totalCostNano + (u.costUsd?.let { usdToNano(it) } ?: 0),
        unpricedRequests = unpricedRequests + if (u.costUsd == null) 1 else 0,
    )

    fun withBalance(usd: Double, nowMillis: Long): CloudUsageSummary =
        copy(balanceNano = usdToNano(usd), costAtBalanceNano = totalCostNano, balanceSetAtMillis = nowMillis)

    companion object {
        const val NANO = 1_000_000_000.0
        const val LOW_BALANCE_USD = 0.50
        fun usdToNano(usd: Double): Long = (usd * NANO).roundToLong()

        /** "$4.97", or "$0.0031" for small amounts. */
        fun formatUsd(usd: Double): String =
            if (kotlin.math.abs(usd) >= 0.01 || usd == 0.0) "$" + "%.2f".format(java.util.Locale.US, usd)
            else "$" + "%.4f".format(java.util.Locale.US, usd)
    }
}

private val Context.usageStore by preferencesDataStore(name = "lgblack_cloud_usage")

/** Persists [CloudUsageSummary] (separate from settings so frequent writes don't re-emit settings). */
class CloudUsageStore(private val context: Context) {
    val summary: Flow<CloudUsageSummary> = context.usageStore.data.map { p ->
        CloudUsageSummary(
            requests = p[REQUESTS] ?: 0,
            lines = p[LINES] ?: 0,
            inputTokens = p[IN] ?: 0,
            outputTokens = p[OUT] ?: 0,
            totalCostNano = p[COST] ?: 0,
            unpricedRequests = p[UNPRICED] ?: 0,
            balanceNano = p[BALANCE],
            costAtBalanceNano = p[COST_AT_BALANCE] ?: 0,
            balanceSetAtMillis = p[BALANCE_AT] ?: 0,
        )
    }

    suspend fun record(u: CloudUsage) = edit { it.plus(u) }

    suspend fun setBalance(usd: Double) = edit { it.withBalance(usd, System.currentTimeMillis()) }

    /** Clears counters and the entered balance. */
    suspend fun reset() = context.usageStore.edit { it.clear() }

    private suspend fun edit(transform: (CloudUsageSummary) -> CloudUsageSummary) = context.usageStore.edit { p ->
        val cur = CloudUsageSummary(
            requests = p[REQUESTS] ?: 0, lines = p[LINES] ?: 0, inputTokens = p[IN] ?: 0, outputTokens = p[OUT] ?: 0,
            totalCostNano = p[COST] ?: 0, unpricedRequests = p[UNPRICED] ?: 0, balanceNano = p[BALANCE],
            costAtBalanceNano = p[COST_AT_BALANCE] ?: 0, balanceSetAtMillis = p[BALANCE_AT] ?: 0,
        )
        val n = transform(cur)
        p[REQUESTS] = n.requests; p[LINES] = n.lines; p[IN] = n.inputTokens; p[OUT] = n.outputTokens
        p[COST] = n.totalCostNano; p[UNPRICED] = n.unpricedRequests
        n.balanceNano?.let { p[BALANCE] = it }
        p[COST_AT_BALANCE] = n.costAtBalanceNano; p[BALANCE_AT] = n.balanceSetAtMillis
    }

    private companion object {
        val REQUESTS = longPreferencesKey("requests")
        val LINES = longPreferencesKey("lines")
        val IN = longPreferencesKey("input_tokens")
        val OUT = longPreferencesKey("output_tokens")
        val COST = longPreferencesKey("cost_nano")
        val UNPRICED = longPreferencesKey("unpriced_requests")
        val BALANCE = longPreferencesKey("balance_nano")
        val COST_AT_BALANCE = longPreferencesKey("cost_at_balance_nano")
        val BALANCE_AT = longPreferencesKey("balance_set_at")
    }
}
