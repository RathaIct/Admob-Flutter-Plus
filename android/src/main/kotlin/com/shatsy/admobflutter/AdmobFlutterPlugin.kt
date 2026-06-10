package com.shatsy.admobflutter

import android.content.Context
import android.app.Activity // Added missing import
import androidx.annotation.NonNull
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.embedding.engine.plugins.activity.ActivityAware
import io.flutter.embedding.engine.plugins.activity.ActivityPluginBinding
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.MethodChannel.MethodCallHandler
import io.flutter.plugin.common.MethodChannel.Result

fun createAdListener(channel: MethodChannel): AdListener {
    return object : AdListener() {
        override fun onAdLoaded() { channel.invokeMethod("loaded", null) }
        override fun onAdFailedToLoad(adError: com.google.android.gms.ads.LoadAdError) { 
            channel.invokeMethod("failedToLoad", hashMapOf("errorCode" to adError.code)) 
        }
        override fun onAdClicked() { channel.invokeMethod("clicked", null) }
        override fun onAdImpression() { channel.invokeMethod("impression", null) }
        override fun onAdOpened() { channel.invokeMethod("opened", null) }
        override fun onAdClosed() { channel.invokeMethod("closed", null) }
    }
}

class AdmobFlutterPlugin : MethodCallHandler, FlutterPlugin, ActivityAware {
    private lateinit var defaultChannel: MethodChannel
    private lateinit var interstitialChannel: MethodChannel
    private lateinit var rewardChannel: MethodChannel
    
    private var context: Context? = null
    var activity: Activity? = null 
    
    private lateinit var admobInterstitial: AdmobInterstitial
    private lateinit var admobReward: AdmobReward

    override fun onAttachedToEngine(@NonNull flutterPluginBinding: FlutterPlugin.FlutterPluginBinding) {
        context = flutterPluginBinding.applicationContext

        // Properly feeding 'this' plugin instance to both constructors
        admobInterstitial = AdmobInterstitial(flutterPluginBinding, this)
        admobReward = AdmobReward(flutterPluginBinding, this)

        defaultChannel = MethodChannel(flutterPluginBinding.binaryMessenger, "admob_flutter")
        defaultChannel.setMethodCallHandler(this)

        interstitialChannel = MethodChannel(flutterPluginBinding.binaryMessenger, "admob_flutter/interstitial")
        interstitialChannel.setMethodCallHandler(admobInterstitial)

        rewardChannel = MethodChannel(flutterPluginBinding.binaryMessenger, "admob_flutter/reward")
        rewardChannel.setMethodCallHandler(admobReward)

        flutterPluginBinding.platformViewRegistry.registerViewFactory("admob_flutter/banner", AdmobBannerFactory(flutterPluginBinding.binaryMessenger))
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        defaultChannel.setMethodCallHandler(null)
        interstitialChannel.setMethodCallHandler(null)
        rewardChannel.setMethodCallHandler(null)
        context = null
    }

    override fun onAttachedToActivity(binding: ActivityPluginBinding) {
        activity = binding.activity
    }

    override fun onDetachedFromActivityForConfigChanges() {
        activity = null
    }

    override fun onReattachedToActivityForConfigChanges(binding: ActivityPluginBinding) {
        activity = binding.activity
    }

    override fun onDetachedFromActivity() {
        activity = null
    }

    override fun onMethodCall(call: MethodCall, result: Result) {
        val safeContext = context 
        if (safeContext == null) {
            return result.error("null_android_context", "Android context is null.", null)
        }

        when (call.method) {
            "initialize" -> {
                MobileAds.initialize(safeContext)
                @Suppress("UNCHECKED_CAST")
                (call.arguments as? ArrayList<String>)?.apply {
                    val configuration = RequestConfiguration.Builder().setTestDeviceIds(this).build()
                    MobileAds.setRequestConfiguration(configuration)
                }
                result.success(null)
            }
            "banner_size" -> {
                val args = call.arguments as HashMap<*, *>
                val name = args["name"] as String
                val width = args["width"] as Int
                val metrics = safeContext.resources.displayMetrics
                
                when (name) {
                    "SMART_BANNER" -> {
                        result.success(hashMapOf(
                                "width" to AdSize.BANNER.getWidthInPixels(safeContext) / metrics.density,
                                "height" to AdSize.BANNER.getHeightInPixels(safeContext) / metrics.density
                        ))
                    }
                    "ADAPTIVE_BANNER" -> {
                        val adSize = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(safeContext, width)
                        result.success(hashMapOf(
                                "width" to adSize.width,
                                "height" to adSize.height
                        ))
                    }
                    else -> result.error("banner_size", "not implemented name", name)
                }
            }
            else -> result.notImplemented()
        }
    }
}