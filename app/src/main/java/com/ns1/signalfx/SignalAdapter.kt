package com.ns1.signalfx

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.libraries.ads.mobile.sdk.banner.AdSize
import com.google.android.libraries.ads.mobile.sdk.banner.AdView
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAd
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAdRequest
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.nativead.MediaView
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAd
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdLoader
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdLoaderCallback
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdRequest
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdView
import com.ns1.signalfx.ads.AdManager
import com.ns1.signalfx.data.Signal
import com.ns1.signalfx.utils.PriceFormatter
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class AdType { NATIVE, BANNER }
data class AdItem(val type: AdType, val id: String)

class SignalAdapter : ListAdapter<Any, RecyclerView.ViewHolder>(AnyDiffCallback()) {

    companion object {
        private const val VIEW_TYPE_SIGNAL = 1
        private const val VIEW_TYPE_MESSAGE = 2
        private const val VIEW_TYPE_NATIVE_AD = 3
        private const val VIEW_TYPE_BANNER_AD = 4

        fun formatTimestamp(isoTimestamp: String?): String {
            if (isoTimestamp.isNullOrBlank()) return ""
            return try {
                val odt = OffsetDateTime.parse(isoTimestamp)
                val localDateTime = odt.atZoneSameInstant(ZoneId.systemDefault())
                val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.getDefault())
                formatter.format(localDateTime)
            } catch (e: Exception) {
                isoTimestamp
            }
        }
    }

    override fun getItemViewType(position: Int): Int {
        return when (val item = getItem(position)) {
            is Signal -> when (item.itemType) {
                "SIGNAL" -> VIEW_TYPE_SIGNAL
                "MESSAGE" -> VIEW_TYPE_MESSAGE
                else -> throw IllegalArgumentException("Invalid type of data at $position")
            }
            is AdItem -> when (item.type) {
                AdType.NATIVE -> VIEW_TYPE_NATIVE_AD
                AdType.BANNER -> VIEW_TYPE_BANNER_AD
            }
            else -> throw IllegalArgumentException("Invalid type of data at $position")
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_TYPE_SIGNAL -> SignalViewHolder(inflater.inflate(R.layout.signal_item, parent, false))
            VIEW_TYPE_MESSAGE -> MessageViewHolder(inflater.inflate(R.layout.message_item, parent, false))
            VIEW_TYPE_NATIVE_AD -> NativeAdViewHolder(inflater.inflate(R.layout.ad_item, parent, false))
            VIEW_TYPE_BANNER_AD -> BannerAdViewHolder(inflater.inflate(R.layout.ad_item, parent, false))
            else -> throw IllegalArgumentException("Invalid view type")
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = getItem(position)
        when (holder) {
            is SignalViewHolder -> holder.bind(item as Signal)
            is MessageViewHolder -> holder.bind(item as Signal)
            is NativeAdViewHolder -> holder.bind(item as AdItem)
            is BannerAdViewHolder -> holder.bind(item as AdItem)
        }
    }

    class SignalViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val cardView: com.google.android.material.card.MaterialCardView = itemView.findViewById(R.id.signal_card)
        private val assetView: TextView = itemView.findViewById(R.id.tv_asset)
        private val actionBadge: TextView = itemView.findViewById(R.id.tv_action_badge)
        private val tvEntryValue: TextView = itemView.findViewById(R.id.tv_entry_value)
        private val tvTpValue: TextView = itemView.findViewById(R.id.tv_tp_value)
        private val tvSlValue: TextView = itemView.findViewById(R.id.tv_sl_value)
        private val ivTp: ImageView = itemView.findViewById(R.id.iv_tp)
        private val ivSl: ImageView = itemView.findViewById(R.id.iv_sl)
        private val btnCopy: ImageButton = itemView.findViewById(R.id.btn_copy)
        private val resultView: TextView = itemView.findViewById(R.id.signal_result)
        private val timestampView: TextView = itemView.findViewById(R.id.signal_timestamp)

        fun bind(signal: Signal) {
            AdManager.incrementSignalsViewed()
            val context = itemView.context
            
            val isBuy = signal.action.equals("BUY", ignoreCase = true)
            val actionColor = if (isBuy) ContextCompat.getColor(context, R.color.buy_text) else ContextCompat.getColor(context, R.color.sell_text)
            
            val assetEmoji = when (signal.asset?.uppercase()) {
                "XAUUSD" -> "🥇 "
                "EURUSD" -> "🇪🇺🇺🇸 "
                "GBPUSD" -> "🇬🇧🇺🇸 "
                "USDJPY" -> "🇺🇸🇯🇵 "
                "BTCUSD" -> "₿ "
                "US30" -> "📈 "
                else -> ""
            }

            assetView.text = String.format("%s%s", assetEmoji, signal.asset?.uppercase() ?: "")
            val actionArrow = if (isBuy) "▲ " else "▼ "
            actionBadge.text = String.format("%s%s", actionArrow, signal.action?.uppercase() ?: "")
            actionBadge.backgroundTintList = ColorStateList.valueOf(actionColor)
            
            cardView.setStrokeColor(ColorStateList.valueOf(actionColor))
            val strokeWidthPx = (1.5 * context.resources.displayMetrics.density).toInt()
            cardView.strokeWidth = strokeWidthPx

            btnCopy.setColorFilter(ContextCompat.getColor(context, R.color.signal_text_secondary), android.graphics.PorterDuff.Mode.SRC_IN)

            val entry = PriceFormatter.format(signal.entryPrice, signal.asset)
            var tp = PriceFormatter.format(signal.takeProfit, signal.asset)
            tp = tp.replace(" | ", "|")

            val sl = PriceFormatter.format(signal.stopLoss, signal.asset)
            val textDark = Color.parseColor("#1A1A1A")
            
            tvEntryValue.text = entry
            tvTpValue.text = tp
            tvSlValue.text = sl
            
            tvEntryValue.setTextColor(textDark)
            tvTpValue.setTextColor(textDark)
            tvSlValue.setTextColor(textDark)
            
            ivTp.setColorFilter(ContextCompat.getColor(context, R.color.buy_text))
            ivSl.setColorFilter(ContextCompat.getColor(context, R.color.sell_text))

            timestampView.text = formatTimestamp(signal.timestamp)

            btnCopy.setOnClickListener {
                val signalText = context.getString(R.string.signal_copy_format,
                    signal.asset, signal.action, entry, tp, sl)
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText("Signal FX", signalText)
                clipboard.setPrimaryClip(clip)
                Toast.makeText(context, R.string.signal_copied, Toast.LENGTH_SHORT).show()
            }

            if (signal.result != null) {
                resultView.visibility = View.VISIBLE
                val isGain = signal.result.equals("GAIN", ignoreCase = true)
                // Texto simples: "GAIN +32.0 pips" / "LOSS -15.0 pips"
                val pips = signal.profitPips?.toDoubleOrNull()
                val resultText = if (pips != null && pips > 0) {
                    val sign = if (isGain) "+" else "-"
                    context.getString(R.string.result_pips_format,
                        if (isGain) context.getString(R.string.result_gain) else context.getString(R.string.result_loss),
                        String.format(Locale.getDefault(), "%s%.1f", sign, pips))
                } else {
                    if (isGain) context.getString(R.string.result_gain) else context.getString(R.string.result_loss)
                }
                resultView.text = resultText
                val resultColor = if (isGain) {
                    ContextCompat.getColor(context, R.color.signal_gain)
                } else {
                    ContextCompat.getColor(context, R.color.signal_loss)
                }
                (resultView.background.mutate() as? android.graphics.drawable.GradientDrawable)?.setColor(resultColor)
            } else {
                resultView.visibility = View.GONE
            }
        }
    }

    class MessageViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val messageTextView: TextView = itemView.findViewById(R.id.message_text)
        private val timestampTextView: TextView = itemView.findViewById(R.id.message_timestamp)

        fun bind(signal: Signal) {
            messageTextView.text = signal.message
            timestampTextView.text = formatTimestamp(signal.timestamp)
        }
    }

    class NativeAdViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val adContainer: FrameLayout = itemView.findViewById(R.id.ad_container)
        private var nativeAd: NativeAd? = null
        private var currentAdItemId: String? = null
        private val handler = android.os.Handler(android.os.Looper.getMainLooper())

        fun bind(item: AdItem) {
            val isNewItem = currentAdItemId != item.id
            currentAdItemId = item.id

            if (isNewItem) {
                adContainer.removeAllViews()
                adContainer.visibility = View.GONE
                loadNativeAd()
            } else {
                adContainer.visibility = if (nativeAd != null) View.VISIBLE else View.GONE
            }
        }

        private fun loadNativeAd(index: Int = 0) {
            val context = itemView.context
            val adUnitId = if (index < AdManager.NATIVE_IDS.size) AdManager.NATIVE_IDS[index] else AdManager.NATIVE_IDS[0]

            val adRequest = NativeAdRequest.Builder(adUnitId, listOf(NativeAd.NativeAdType.NATIVE)).build()

            val adCallback = object : NativeAdLoaderCallback {
                override fun onNativeAdLoaded(ad: NativeAd) {
                    handler.post {
                        nativeAd?.destroy()
                        nativeAd = ad
                        val adView = LayoutInflater.from(context).inflate(R.layout.native_ad_layout, null) as NativeAdView
                        populateNativeAdView(ad, adView)
                        adContainer.removeAllViews()
                        adContainer.addView(adView)
                        adContainer.visibility = View.VISIBLE
                    }
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    Log.e("AdManager", "Native Ad failed: $adUnitId - ${adError.message}")
                    handler.post {
                        if (index + 1 < AdManager.NATIVE_IDS.size) {
                            loadNativeAd(index + 1)
                        } else {
                            adContainer.visibility = View.GONE
                            handler.postDelayed({ loadNativeAd(0) }, 10000)
                        }
                    }
                }
            }

            NativeAdLoader.load(adRequest, adCallback)
        }

        private fun populateNativeAdView(nativeAd: NativeAd, adView: NativeAdView) {
            adView.headlineView = adView.findViewById(R.id.ad_headline)
            adView.bodyView = adView.findViewById(R.id.ad_body)
            adView.callToActionView = adView.findViewById(R.id.ad_call_to_action)
            adView.iconView = adView.findViewById(R.id.ad_app_icon)
            val mediaView: MediaView = adView.findViewById(R.id.ad_media)

            (adView.headlineView as TextView).text = nativeAd.headline

            if (nativeAd.body == null) {
                adView.bodyView?.visibility = View.INVISIBLE
            } else {
                adView.bodyView?.visibility = View.VISIBLE
                (adView.bodyView as TextView).text = nativeAd.body
            }

            if (nativeAd.callToAction == null) {
                adView.callToActionView?.visibility = View.INVISIBLE
            } else {
                adView.callToActionView?.visibility = View.VISIBLE
                (adView.callToActionView as android.widget.Button).text = nativeAd.callToAction
            }

            if (nativeAd.icon == null) {
                adView.iconView?.visibility = View.GONE
            } else {
                (adView.iconView as ImageView).setImageDrawable(nativeAd.icon?.drawable)
                adView.iconView?.visibility = View.VISIBLE
            }

            adView.registerNativeAd(nativeAd, mediaView)
        }
    }

    class BannerAdViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val adContainer: FrameLayout = itemView.findViewById(R.id.ad_container)
        private var currentAdItemId: String? = null
        private val handler = android.os.Handler(android.os.Looper.getMainLooper())

        fun bind(item: AdItem) {
            val isNewItem = currentAdItemId != item.id
            currentAdItemId = item.id

            if (isNewItem) {
                adContainer.removeAllViews()
                adContainer.visibility = View.GONE
                loadBannerAd()
            } else {
                adContainer.visibility = if (adContainer.childCount > 0) View.VISIBLE else View.GONE
            }
        }

        private fun loadBannerAd(index: Int = 0) {
            val context = itemView.context
            val adUnitId = if (index < AdManager.BANNER_IDS.size) AdManager.BANNER_IDS[index] else AdManager.BANNER_IDS[0]

            val adView = AdView(context)
            val adSize = AdSize.BANNER
            val adRequest = BannerAdRequest.Builder(adUnitId, adSize).build()

            adView.loadAd(adRequest, object : AdLoadCallback<BannerAd> {
                override fun onAdLoaded(ad: BannerAd) {
                    handler.post {
                        adContainer.removeAllViews()
                        adContainer.addView(adView)
                        adContainer.visibility = View.VISIBLE
                    }
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    Log.e("AdManager", "Banner Ad failed: $adUnitId - ${adError.message}")
                    handler.post {
                        if (index + 1 < AdManager.BANNER_IDS.size) {
                            loadBannerAd(index + 1)
                        } else {
                            adContainer.visibility = View.GONE
                            handler.postDelayed({ loadBannerAd(0) }, 10000)
                        }
                    }
                }
            })
        }
    }

    class AnyDiffCallback : DiffUtil.ItemCallback<Any>() {
        override fun areItemsTheSame(oldItem: Any, newItem: Any): Boolean {
            return when {
                oldItem is Signal && newItem is Signal -> oldItem.id == newItem.id
                oldItem is AdItem && newItem is AdItem -> oldItem.id == newItem.id
                else -> oldItem == newItem
            }
        }

        override fun areContentsTheSame(oldItem: Any, newItem: Any): Boolean {
            return when {
                oldItem is Signal && newItem is Signal -> oldItem == newItem
                oldItem is AdItem && newItem is AdItem -> oldItem == newItem
                else -> oldItem == newItem
            }
        }
    }
}
