package com.ns1.signalfx

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.os.LocaleListCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.libraries.ads.mobile.sdk.MobileAds
import com.google.android.libraries.ads.mobile.sdk.banner.AdSize
import com.google.android.libraries.ads.mobile.sdk.banner.AdView
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAd
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAdRequest
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig
import com.google.firebase.messaging.FirebaseMessaging
import com.ns1.signalfx.ads.AdManager
import com.ns1.signalfx.data.Signal
import com.ns1.signalfx.data.SignalDatabase
import com.ns1.signalfx.databinding.ActivityMainBinding
import com.ns1.signalfx.utils.AppRatingManager
import com.ns1.signalfx.utils.AppUpdateHelper
import com.ns1.signalfx.utils.PriceFetcher
import com.ns1.signalfx.utils.PriceFormatter
import com.ns1.signalfx.utils.RateHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val tag = "MainActivity"
    private lateinit var binding: ActivityMainBinding
    private lateinit var signalAdapter: SignalAdapter
    private val signalDao by lazy { SignalDatabase.getDatabase(this).signalDao() }
    private var goldPriceJob: Job? = null

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { isGranted: Boolean ->
        if (isGranted) {
            Log.d(tag, "POST_NOTIFICATIONS permission granted")
        } else {
            Log.w(tag, "POST_NOTIFICATIONS permission denied")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        lifecycleScope.launch(Dispatchers.IO) {
            val config = InitializationConfig.Builder("ca-app-pub-3380672599204117~7535545552").build()
            MobileAds.initialize(this@MainActivity, config) {
                Log.d(tag, "MobileAds initialized")
                // Load ads on main thread after initialization
                runOnUiThread {
                    AdManager.loadInterstitial(this@MainActivity)
                    AdManager.loadRewarded(this@MainActivity)
                    AdManager.loadAppOpenAd()
                }
            }
        }

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        setupRecyclerView()
        observeItems()
        setupFirebase()
        askNotificationPermission()
        RateHelper.appLaunched(this)
        AppUpdateHelper.checkForUpdates(this)
        startGoldPriceUpdates()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        val fromNotification = intent.getBooleanExtra("from_notification", false)
        if (fromNotification) {
            intent.removeExtra("from_notification")
            AdManager.showInterstitial(this, force = true)
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                // Permission is already granted
            } else {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                val anchorView = findViewById<View>(R.id.toolbar)
                val popupMenu = PopupMenu(this, anchorView)
                popupMenu.menuInflater.inflate(R.menu.nav_drawer_menu, popupMenu.menu)

                // Forçar exibição de ícones usando reflexão
                try {
                    val fields = popupMenu.javaClass.declaredFields
                    for (field in fields) {
                        if ("mPopup" == field.name) {
                            field.isAccessible = true
                            val menuHelper = field.get(popupMenu)
                            val classPopupHelper = Class.forName(menuHelper.javaClass.name)
                            val setForceIcons = classPopupHelper.getMethod("setForceShowIcon", Boolean::class.javaPrimitiveType)
                            setForceIcons.invoke(menuHelper, true)
                            break
                        }
                    }
                } catch (e: Exception) {
                    Log.e(tag, "Erro ao forçar ícones no menu", e)
                }

                popupMenu.setOnMenuItemClickListener { menuItem ->
                    onOptionsItemSelected(menuItem)
                }
                popupMenu.show()
                true
            }
            R.id.action_clear -> {
                lifecycleScope.launch {
                    signalDao.clearAll()
                }
                true
            }
            R.id.action_share -> {
                val storeLink = "https://play.google.com/store/apps/details?id=${packageName}"
                val shareText = getString(R.string.share_app_text, storeLink)
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                startActivity(Intent.createChooser(shareIntent, getString(R.string.share_app_title)))
                true
            }
            R.id.action_support -> {
                AdManager.showRewarded(this) {
                    Toast.makeText(this, R.string.support_thanks, Toast.LENGTH_SHORT).show()
                }
                true
            }
            R.id.action_rate -> {
                AppRatingManager.openPlayStore(this)
                true
            }
            R.id.action_language -> {
                showLanguageSelectionDialog()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun showLanguageSelectionDialog() {
        val languages = arrayOf(
            getString(R.string.language_english),
            getString(R.string.language_portuguese),
            getString(R.string.language_spanish),
            getString(R.string.language_hindi),
            getString(R.string.language_indonesian)
        )
        val languageCodes = arrayOf("en", "pt", "es", "hi", "in")

        val currentAppLocale = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        val currentLanguageIndex = languageCodes.indexOf(currentAppLocale.ifEmpty { "en" })

        AlertDialog.Builder(this)
            .setTitle(R.string.dialog_select_language)
            .setSingleChoiceItems(languages, currentLanguageIndex) { dialog, which ->
                val selectedLanguageCode = languageCodes[which]
                val newLocale = LocaleListCompat.forLanguageTags(selectedLanguageCode)
                AppCompatDelegate.setApplicationLocales(newLocale)
                dialog.dismiss()
            }
            .setNegativeButton(R.string.dialog_cancel) { dialog, _ ->
                dialog.dismiss()
            }
            .create()
            .show()
    }

    private fun setupRecyclerView() {
        signalAdapter = SignalAdapter()
        binding.recyclerSignals.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = signalAdapter
        }
    }

    private fun observeItems() {
        lifecycleScope.launch {
            signalDao.getAllItems().collectLatest { items ->
                Log.d(tag, "observeItems emitted ${items.size} items")
                if (items.isEmpty()) {
                    binding.recyclerSignals.visibility = View.GONE
                    binding.layoutWaiting.visibility = View.VISIBLE
                    binding.bannerContainer.visibility = View.VISIBLE
                    loadBottomBanner()
                    signalAdapter.submitList(emptyList())
                    startGoldPriceUpdates()
                } else {
                    stopGoldPriceUpdates()
                    binding.recyclerSignals.visibility = View.VISIBLE
                    binding.layoutWaiting.visibility = View.GONE

                    if (items.size >= 2) {
                        binding.bannerContainer.visibility = View.GONE
                        binding.bannerContainer.removeAllViews()
                    } else {
                        binding.bannerContainer.visibility = View.VISIBLE
                        loadBottomBanner()
                    }
                    
                    val listWithAds = mutableListOf<Any>()
                    var adCounter = 0
                    
                    // Start with a Banner ad at the top before any signals
                    listWithAds.add(AdItem(AdType.BANNER, "ad_start_BANNER"))
                    adCounter++

                    items.forEachIndexed { index, signal ->
                        listWithAds.add(signal)
                        if ((index + 1) % 2 == 0) {
                            val adType = if (adCounter % 2 == 0) AdType.BANNER else AdType.NATIVE
                            listWithAds.add(AdItem(adType, "ad_${index}_${adType.name}"))
                            adCounter++
                        }
                    }
                    signalAdapter.submitList(listWithAds)
                }
            }
        }
    }

    private fun startGoldPriceUpdates() {
        if (goldPriceJob?.isActive == true && binding.pricesListContainer.childCount > 0) return
        goldPriceJob?.cancel()

        goldPriceJob = lifecycleScope.launch {
            while (true) {
                binding.priceProgress.visibility = View.VISIBLE
                Log.d(tag, "Fetching prices...")
                val prices = PriceFetcher.fetchPrices()
                Log.d(tag, "Fetched ${prices.size} prices")
                binding.priceProgress.visibility = View.GONE

                if (prices.isNotEmpty()) {
                    binding.pricesListContainer.removeAllViews()
                    prices.forEachIndexed { index, price ->
                        Log.d(tag, "Adding price card $index: ${price.code} ${price.name}")
                        val cardView = layoutInflater.inflate(R.layout.price_card_item, binding.pricesListContainer, false)
                        
                        val nameTv = cardView.findViewById<android.widget.TextView>(R.id.asset_name)
                        val bidTv = cardView.findViewById<android.widget.TextView>(R.id.bid_price)
                        val askTv = cardView.findViewById<android.widget.TextView>(R.id.ask_price)
                        val highTv = cardView.findViewById<android.widget.TextView>(R.id.high_price)
                        val lowTv = cardView.findViewById<android.widget.TextView>(R.id.low_price)

                        val assetName = when {
                            price.code.contains("BTC", ignoreCase = true) || price.name.contains("Bitcoin", ignoreCase = true) -> getString(R.string.price_btc_name)
                            price.code.contains("XAU", ignoreCase = true) || price.name.contains("Ouro", ignoreCase = true) || price.name.contains("Gold", ignoreCase = true) -> getString(R.string.price_xau_name)
                            price.code.contains("USD", ignoreCase = true) || price.name.contains("Dólar", ignoreCase = true) || price.name.contains("Dollar", ignoreCase = true) -> getString(R.string.price_usd_name)
                            else -> price.name
                        }

                        nameTv.text = assetName
                        bidTv.text = "$ ${PriceFormatter.format(price.bid, price.code)}"
                        askTv.text = "$ ${PriceFormatter.format(price.ask, price.code)}"
                        highTv.text = getString(R.string.price_high, PriceFormatter.format(price.high, price.code))
                        lowTv.text = getString(R.string.price_low, PriceFormatter.format(price.low, price.code))

                        binding.pricesListContainer.addView(cardView)

                        // Insert ad between Gold and Bitcoin
                        if (index == 0 && prices.size > 1) {
                            val adContainer = android.widget.FrameLayout(this@MainActivity).apply {
                                layoutParams = android.widget.LinearLayout.LayoutParams(
                                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                                ).apply {
                                    setMargins(0, 16, 0, 16)
                                }
                            }
                            binding.pricesListContainer.addView(adContainer)
                            loadPriceBanner(adContainer)
                        }
                    }
                }
                delay(60000)
            }
        }
    }

    private fun stopGoldPriceUpdates() {
        goldPriceJob?.cancel()
        goldPriceJob = null
        binding.pricesListContainer.removeAllViews()
        binding.priceProgress.visibility = View.GONE
    }

    private fun loadBottomBanner(index: Int = 0) {
        if (index >= AdManager.BANNER_IDS.size) return
        if (binding.bannerContainer.childCount > 0) return

        val adView = AdView(this)
        binding.bannerContainer.removeAllViews()
        binding.bannerContainer.addView(adView)

        val adSize = AdSize.BANNER
        val adRequest = BannerAdRequest.Builder(AdManager.BANNER_IDS[index], adSize).build()
        
        adView.loadAd(adRequest, object : AdLoadCallback<BannerAd> {
            override fun onAdLoaded(ad: BannerAd) {
                Log.d(tag, "Banner loaded: ${AdManager.BANNER_IDS[index]}")
            }

            override fun onAdFailedToLoad(adError: LoadAdError) {
                Log.d(tag, "Banner failed: ${AdManager.BANNER_IDS[index]} - ${adError.message}")
                runOnUiThread {
                    loadBottomBanner(index + 1)
                }
            }
        })
    }

    private fun loadPriceBanner(container: android.view.ViewGroup, index: Int = 0) {
        if (index >= AdManager.BANNER_IDS.size) return

        val adView = AdView(this)
        container.removeAllViews()
        container.addView(adView)

        val adSize = AdSize.BANNER
        val adRequest = BannerAdRequest.Builder(AdManager.BANNER_IDS[index], adSize).build()

        adView.loadAd(adRequest, object : AdLoadCallback<BannerAd> {
            override fun onAdLoaded(ad: BannerAd) {
                Log.d(tag, "Price banner loaded")
            }

            override fun onAdFailedToLoad(adError: LoadAdError) {
                Log.d(tag, "Price banner failed: ${adError.message}")
                runOnUiThread {
                    container.removeAllViews()
                    loadPriceBanner(container, index + 1)
                }
            }
        })
    }

    private fun setupFirebase() {
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (!task.isSuccessful) {
                Log.w(tag, "Fetching FCM registration token failed", task.exception)
                return@addOnCompleteListener
            }
            val token = task.result
            Log.d(tag, getString(R.string.fcm_token_log, token))
        }

        FirebaseMessaging.getInstance().subscribeToTopic("signals")
            .addOnCompleteListener { task ->
                val msg = if (task.isSuccessful) getString(R.string.subscribed_topic_success) else getString(R.string.subscribed_topic_fail)
                Log.d(tag, msg)
            }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        when (level) {
            TRIM_MEMORY_RUNNING_MODERATE,
            TRIM_MEMORY_RUNNING_LOW,
            TRIM_MEMORY_RUNNING_CRITICAL -> {
                // Liberar recursos de UI ou cache se necessário
                Log.d(tag, "System is under memory pressure. Trimming resources. Level: $level")
            }
            TRIM_MEMORY_UI_HIDDEN -> {
                // O app foi para background, liberar bitmaps pesados ou cache de UI
                Log.d(tag, "App went to background. Releasing UI resources.")
            }
            else -> {
                // Níveis mais altos indicam que o app pode ser morto em breve
                Log.d(tag, "High memory pressure. Level: $level")
            }
        }
    }
}
