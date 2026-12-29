package com.ns1.signalfx

import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.libraries.ads.mobile.sdk.common.AdEventCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAd
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.rewarded.OnUserEarnedRewardListener
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardItem
import com.google.android.libraries.ads.mobile.sdk.rewardedinterstitial.RewardedInterstitialAd
import com.google.android.libraries.ads.mobile.sdk.rewardedinterstitial.RewardedInterstitialAdEventCallback
import com.ns1.signalfx.databinding.ActivityImFeelingLuckyBinding

class ImFeelingLuckyActivity : AppCompatActivity() {

    private lateinit var binding: ActivityImFeelingLuckyBinding
    private val TAG = "PremiumActivity"
    
    private val adUnits = listOf(
        AdConfig("ca-app-pub-3380672599204117/6106160800", AdType.INTERSTITIAL),
        AdConfig("ca-app-pub-3380672599204117/7347924438", AdType.INTERSTITIAL),
        AdConfig("ca-app-pub-3380672599204117/6289616338", AdType.REWARDED_INTERSTITIAL),
        AdConfig("ca-app-pub-3380672599204117/6726627818", AdType.REWARDED_INTERSTITIAL),
        AdConfig("ca-app-pub-3380672599204117/8756374877", AdType.INTERSTITIAL),
        AdConfig("ca-app-pub-3380672599204117/4159111166", AdType.INTERSTITIAL)
    )
    
    private var currentAdIndex = 0
    private var adsShownCount = 0
    private val TARGET_ADS_COUNT = 3

    enum class AdType { INTERSTITIAL, REWARDED_INTERSTITIAL }
    data class AdConfig(val id: String, val type: AdType)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityImFeelingLuckyBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = getString(R.string.premium_signal_title)

        updateUI()
        startAdSequence()
    }

    private fun updateUI() {
        binding.tvStatus.text = getString(R.string.premium_unlocking_status, adsShownCount, TARGET_ADS_COUNT)
        binding.tvDescription.text = getString(R.string.premium_unlocking_description, TARGET_ADS_COUNT)
    }

    private fun startAdSequence() {
        if (adsShownCount >= TARGET_ADS_COUNT) {
            showSuccessMessage()
            return
        }
        tryNextAd()
    }

    private fun tryNextAd() {
        if (currentAdIndex >= adUnits.size) {
            if (adsShownCount > 0) {
                showSuccessMessage()
            } else {
                Toast.makeText(this, "No ads available at the moment. Please try again later.", Toast.LENGTH_SHORT).show()
                finish()
            }
            return
        }

        val currentAd = adUnits[currentAdIndex]
        val adRequest = AdRequest.Builder(currentAd.id).build()

        if (currentAd.type == AdType.INTERSTITIAL) {
            loadInterstitial(adRequest)
        } else {
            loadRewardedInterstitial(adRequest)
        }
    }

    private fun loadInterstitial(adRequest: AdRequest) {
        InterstitialAd.load(adRequest, object : AdLoadCallback<InterstitialAd> {
            override fun onAdFailedToLoad(adError: LoadAdError) {
                runOnUiThread {
                    currentAdIndex++
                    tryNextAd()
                }
            }

            override fun onAdLoaded(ad: InterstitialAd) {
                runOnUiThread {
                    showInterstitial(ad)
                }
            }
        })
    }

    private fun loadRewardedInterstitial(adRequest: AdRequest) {
        RewardedInterstitialAd.load(adRequest, object : AdLoadCallback<RewardedInterstitialAd> {
            override fun onAdFailedToLoad(adError: LoadAdError) {
                runOnUiThread {
                    currentAdIndex++
                    tryNextAd()
                }
            }

            override fun onAdLoaded(ad: RewardedInterstitialAd) {
                runOnUiThread {
                    showRewardedInterstitial(ad)
                }
            }
        })
    }

    private fun showInterstitial(ad: InterstitialAd) {
        ad.adEventCallback = createInterstitialCallback()
        ad.show(this)
    }

    private fun showRewardedInterstitial(ad: RewardedInterstitialAd) {
        ad.adEventCallback = createRewardedInterstitialCallback()
        ad.show(this, object : OnUserEarnedRewardListener {
            override fun onUserEarnedReward(reward: RewardItem) {
                // Reward handled in onAdDismissed for sequence flow
            }
        })
    }

    private fun createInterstitialCallback() = object : InterstitialAdEventCallback {
        override fun onAdDismissedFullScreenContent() {
            runOnUiThread {
                adsShownCount++
                currentAdIndex++ 
                updateUI()
                startAdSequence()
            }
        }

        override fun onAdFailedToShowFullScreenContent(error: FullScreenContentError) {
            runOnUiThread {
                currentAdIndex++
                tryNextAd()
            }
        }
    }

    private fun createRewardedInterstitialCallback() = object : RewardedInterstitialAdEventCallback {
        override fun onAdDismissedFullScreenContent() {
            runOnUiThread {
                adsShownCount++
                currentAdIndex++ 
                updateUI()
                startAdSequence()
            }
        }

        override fun onAdFailedToShowFullScreenContent(error: FullScreenContentError) {
            runOnUiThread {
                currentAdIndex++
                tryNextAd()
            }
        }
    }

    private fun showSuccessMessage() {
        Toast.makeText(this, getString(R.string.premium_unlocked_message), Toast.LENGTH_LONG).show()
        finish()
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }
}
