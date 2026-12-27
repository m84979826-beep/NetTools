package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.adivery.sdk.Adivery
import com.adivery.sdk.AdiveryListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

object AdiveryConfig {
    const val APP_KEY = "794db77b-c37e-46fc-8888-c181ab6d6043"
    const val BANNER_PLACEMENT_ID = "574302b1-1c3a-4590-9b8e-b695fab869b9"
    const val REWARDED_PLACEMENT_ID = "c6c9a3d0-b104-41ed-8f2b-0ddf338f4a4a"
}

sealed class RewardedAdResult {
    data object RewardEarned : RewardedAdResult()
    data object ClosedWithoutReward : RewardedAdResult()
    data class Failed(val reason: String) : RewardedAdResult()
}

class AdiveryManager(private val appContext: Context) {
    private val tag = "AdiveryManager"

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    private val _isRewardedLoaded = MutableStateFlow(false)
    val isRewardedLoaded: StateFlow<Boolean> = _isRewardedLoaded.asStateFlow()

    private val _isRewardedLoading = MutableStateFlow(false)
    val isRewardedLoading: StateFlow<Boolean> = _isRewardedLoading.asStateFlow()

    private val _isShowingRewarded = MutableStateFlow(false)
    val isShowingRewarded: StateFlow<Boolean> = _isShowingRewarded.asStateFlow()

    private val isRequestActive = AtomicBoolean(false)
    private var pendingCallback: ((RewardedAdResult) -> Unit)? = null
    private var pendingProviderRegistered = false

    fun initialize(application: android.app.Application) {
        if (_isInitialized.value) return
        try {
            Adivery.configure(application, AdiveryConfig.APP_KEY)
            Adivery.setLoggingEnabled(false)
            registerGlobalListener()
            _isInitialized.value = true
            preloadRewardedAd()
        } catch (t: Throwable) {
            Log.e(tag, "Failed to initialize Adivery SDK", t)
            _isInitialized.value = false
        }
    }

    private fun registerGlobalListener() {
        if (pendingProviderRegistered) return
        pendingProviderRegistered = true
        try {
            Adivery.addGlobalListener(object : AdiveryListener() {
                override fun onRewardedAdLoaded(placementId: String) {
                    if (placementId == AdiveryConfig.REWARDED_PLACEMENT_ID) {
                        _isRewardedLoaded.value = true
                        _isRewardedLoading.value = false
                    }
                }

                override fun onRewardedAdShown(placementId: String) {
                    if (placementId == AdiveryConfig.REWARDED_PLACEMENT_ID) {
                        _isShowingRewarded.value = true
                    }
                }

                override fun onRewardedAdClosed(placementId: String, isRewarded: Boolean) {
                    if (placementId == AdiveryConfig.REWARDED_PLACEMENT_ID) {
                        _isShowingRewarded.value = false
                        _isRewardedLoaded.value = false
                        val callback = pendingCallback
                        pendingCallback = null
                        isRequestActive.set(false)
                        if (isRewarded) {
                            callback?.invoke(RewardedAdResult.RewardEarned)
                        } else {
                            callback?.invoke(RewardedAdResult.ClosedWithoutReward)
                        }
                        preloadRewardedAd()
                    }
                }

                override fun log(placementId: String, message: String) {
                    Log.d(tag, "[$placementId] $message")
                    if (placementId == AdiveryConfig.REWARDED_PLACEMENT_ID) {
                        val lower = message.lowercase()
                        if (lower.contains("error") || lower.contains("failed") || lower.contains("no fill") || lower.contains("unavailable")) {
                            _isRewardedLoading.value = false
                            _isRewardedLoaded.value = false
                            _isShowingRewarded.value = false
                            if (isRequestActive.compareAndSet(true, false)) {
                                val callback = pendingCallback
                                pendingCallback = null
                                callback?.invoke(RewardedAdResult.Failed(message))
                            }
                        }
                    }
                }
            })
        } catch (t: Throwable) {
            Log.e(tag, "Failed to attach Adivery listener", t)
        }
    }

    fun preloadRewardedAd() {
        if (!_isInitialized.value) return
        if (_isRewardedLoading.value || _isRewardedLoaded.value) return
        try {
            _isRewardedLoading.value = true
            Adivery.prepareRewardedAd(appContext, AdiveryConfig.REWARDED_PLACEMENT_ID)
        } catch (t: Throwable) {
            _isRewardedLoading.value = false
            Log.e(tag, "Error preparing rewarded ad", t)
        }
    }

    /**
     * Shows ONE full-screen rewarded advertisement and invokes [onResult] strictly from
     * the official Adivery SDK callback. Never grants reward without `isRewarded == true`.
     * Prevents duplicate concurrent activation requests.
     */
    fun showRewardedAdForDns(
        activity: Activity?,
        onResult: (RewardedAdResult) -> Unit
    ) {
        if (!isRequestActive.compareAndSet(false, true)) {
            return
        }

        if (!_isInitialized.value) {
            isRequestActive.set(false)
            onResult(RewardedAdResult.Failed("SDK_NOT_INITIALIZED"))
            return
        }

        if (activity == null || activity.isFinishing) {
            isRequestActive.set(false)
            onResult(RewardedAdResult.Failed("ACTIVITY_UNAVAILABLE"))
            return
        }

        val ready = try {
            Adivery.isLoaded(AdiveryConfig.REWARDED_PLACEMENT_ID)
        } catch (t: Throwable) {
            Log.e(tag, "isLoaded check failed", t)
            false
        }

        if (!ready) {
            _isRewardedLoaded.value = false
            isRequestActive.set(false)
            preloadRewardedAd()
            onResult(RewardedAdResult.Failed("AD_NOT_READY"))
            return
        }

        pendingCallback = onResult
        try {
            Adivery.showAd(AdiveryConfig.REWARDED_PLACEMENT_ID)
        } catch (t: Throwable) {
            Log.e(tag, "Failed to show rewarded ad", t)
            pendingCallback = null
            isRequestActive.set(false)
            preloadRewardedAd()
            onResult(RewardedAdResult.Failed(t.message ?: "SHOW_FAILED"))
        }
    }

    fun cancelPendingIfStale() {
        if (isRequestActive.get() && !_isShowingRewarded.value) {
            pendingCallback = null
            isRequestActive.set(false)
        }
    }
}
