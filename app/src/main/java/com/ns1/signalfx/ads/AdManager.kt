package com.ns1.signalfx.ads

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.libraries.ads.mobile.sdk.appopen.AppOpenAd
import com.google.android.libraries.ads.mobile.sdk.appopen.AppOpenAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAd
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.rewarded.OnUserEarnedRewardListener
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardItem
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAd
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAdEventCallback

object AdManager {
    private const val TAG = "AdManager"
    private val mainHandler = Handler(Looper.getMainLooper())

    private const val PREFIX = "ca-app-pub-3380672599204117/"

    val APP_OPEN_ID = "${PREFIX}7687895085"
    val BANNER_IDS = listOf("${PREFIX}4046596378", "${PREFIX}3368773670")
    val NATIVE_IDS = listOf("${PREFIX}4378146163", "${PREFIX}2846029499")
    val INTERSTITIAL_IDS = listOf(
        "${PREFIX}6106160800",
        "${PREFIX}7347924438"
    )
    val REWARDED_IDS = listOf("${PREFIX}8756374877", "${PREFIX}4159111166")

    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null
    private var appOpenAd: AppOpenAd? = null
    private var isShowingAppOpenAd = false
    private var loadTime: Long = 0
    
    private var lastAdTime: Long = 0
    private var signalsViewedCount: Int = 0
    private const val INTERSTITIAL_COOLDOWN = 10 * 60 * 1000 // 10 minutes
    private const val MIN_SIGNALS_VIEWED = 10

    fun incrementSignalsViewed() {
        signalsViewedCount++
    }

    fun canShowInterstitial(): Boolean {
        val currentTime = System.currentTimeMillis()
        val timePassed = currentTime - lastAdTime
        return (timePassed >= INTERSTITIAL_COOLDOWN) && (signalsViewedCount >= MIN_SIGNALS_VIEWED)
    }

    fun loadInterstitial(activity: Activity, index: Int = 0) {
        if (index >= INTERSTITIAL_IDS.size) {
            Log.d(TAG, "All interstitial units failed to load")
            return
        }

        val adRequest = AdRequest.Builder(INTERSTITIAL_IDS[index]).build()
        InterstitialAd.load(adRequest, object : AdLoadCallback<InterstitialAd> {
            override fun onAdFailedToLoad(adError: LoadAdError) {
                Log.d(TAG, "Interstitial failed to load: ${INTERSTITIAL_IDS[index]} - ${adError.message}")
                interstitialAd = null
                loadInterstitial(activity, index + 1)
            }

            override fun onAdLoaded(ad: InterstitialAd) {
                Log.d(TAG, "Interstitial loaded: ${INTERSTITIAL_IDS[index]}")
                interstitialAd = ad
            }
        })
    }

    fun showInterstitial(activity: Activity, force: Boolean = false, onAdDismissed: () -> Unit = {}) {
        if (interstitialAd != null && (force || canShowInterstitial())) {
            showAdInternal(activity, onAdDismissed)
        } else {
            if (force) {
                Log.d(TAG, "Interstitial not ready on notification click, loading urgently...")
                loadAndShowInterstitial(activity, onAdDismissed)
            } else {
                Log.d(TAG, "Interstitial not ready or cooldown in effect")
                if (interstitialAd == null) loadInterstitial(activity)
                onAdDismissed()
            }
        }
    }

    private fun loadAndShowInterstitial(activity: Activity, onAdDismissed: () -> Unit, index: Int = 0) {
        if (index >= INTERSTITIAL_IDS.size) {
            onAdDismissed()
            return
        }
        val adRequest = AdRequest.Builder(INTERSTITIAL_IDS[index]).build()
        InterstitialAd.load(adRequest, object : AdLoadCallback<InterstitialAd> {
            override fun onAdFailedToLoad(adError: LoadAdError) {
                loadAndShowInterstitial(activity, onAdDismissed, index + 1)
            }
            override fun onAdLoaded(ad: InterstitialAd) {
                interstitialAd = ad
                showAdInternal(activity, onAdDismissed)
            }
        })
    }

    private fun showAdInternal(activity: Activity, onAdDismissed: () -> Unit) {
        interstitialAd?.adEventCallback = object : InterstitialAdEventCallback {
            override fun onAdDismissedFullScreenContent() {
                Log.d(TAG, "Interstitial dismissed")
                interstitialAd = null
                lastAdTime = System.currentTimeMillis()
                signalsViewedCount = 0
                loadInterstitial(activity)
                mainHandler.post { onAdDismissed() }
            }

            override fun onAdFailedToShowFullScreenContent(fullScreenContentError: FullScreenContentError) {
                Log.d(TAG, "Interstitial failed to show: ${fullScreenContentError.message}")
                interstitialAd = null
                mainHandler.post { onAdDismissed() }
            }

            override fun onAdShowedFullScreenContent() {
                Log.d(TAG, "Interstitial showed")
            }
        }
        interstitialAd?.show(activity)
    }

    fun loadRewarded(activity: Activity, index: Int = 0) {
        if (index >= REWARDED_IDS.size) {
            Log.d(TAG, "All rewarded units failed to load")
            return
        }

        val adRequest = AdRequest.Builder(REWARDED_IDS[index]).build()
        RewardedAd.load(adRequest, object : AdLoadCallback<RewardedAd> {
            override fun onAdFailedToLoad(adError: LoadAdError) {
                Log.d(TAG, "Rewarded failed to load: ${REWARDED_IDS[index]} - ${adError.message}")
                rewardedAd = null
                loadRewarded(activity, index + 1)
            }

            override fun onAdLoaded(ad: RewardedAd) {
                Log.d(TAG, "Rewarded loaded: ${REWARDED_IDS[index]}")
                rewardedAd = ad
            }
        })
    }

    fun showRewarded(activity: Activity, onRewarded: () -> Unit) {
        if (rewardedAd != null) {
            rewardedAd?.adEventCallback = object : RewardedAdEventCallback {
                override fun onAdDismissedFullScreenContent() {
                    rewardedAd = null
                    loadRewarded(activity)
                }

                override fun onAdFailedToShowFullScreenContent(fullScreenContentError: FullScreenContentError) {
                    rewardedAd = null
                    loadRewarded(activity)
                }
            }
            rewardedAd?.show(activity, object : OnUserEarnedRewardListener {
                override fun onUserEarnedReward(reward: RewardItem) {
                    mainHandler.post { onRewarded() }
                }
            })
        } else {
            Log.d(TAG, "Rewarded ad not ready")
            loadRewarded(activity)
        }
    }

    fun loadAppOpenAd() {
        val request = AdRequest.Builder(APP_OPEN_ID).build()
        AppOpenAd.load(request, object : AdLoadCallback<AppOpenAd> {
            override fun onAdLoaded(ad: AppOpenAd) {
                appOpenAd = ad
                loadTime = System.currentTimeMillis()
                Log.d(TAG, "App Open Ad loaded")
            }

            override fun onAdFailedToLoad(adError: LoadAdError) {
                Log.d(TAG, "App Open Ad failed to load: ${adError.message}")
            }
        })
    }

    private fun isAdAvailable(): Boolean {
        return appOpenAd != null && (System.currentTimeMillis() - loadTime < 4 * 3600000)
    }

    fun showAppOpenAd(activity: Activity) {
        if (isShowingAppOpenAd || !isAdAvailable()) {
            loadAppOpenAd()
            return
        }

        appOpenAd?.adEventCallback = object : AppOpenAdEventCallback {
            override fun onAdDismissedFullScreenContent() {
                appOpenAd = null
                isShowingAppOpenAd = false
                loadAppOpenAd()
            }

            override fun onAdFailedToShowFullScreenContent(fullScreenContentError: FullScreenContentError) {
                appOpenAd = null
                isShowingAppOpenAd = false
                loadAppOpenAd()
            }

            override fun onAdShowedFullScreenContent() {
                isShowingAppOpenAd = true
            }
        }
        appOpenAd?.show(activity)
    }
}
