package com.shatsy.admobflutter

import android.os.Bundle
import android.app.Activity
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

class AdmobInterstitial(
  private val flutterPluginBinding: FlutterPlugin.FlutterPluginBinding,
  private val pluginInstance: AdmobFlutterPlugin // Added missing constructor reference link
): MethodChannel.MethodCallHandler {

  companion object {
    val allAds: MutableMap<Int, InterstitialAd?> = mutableMapOf()
  }

  override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
    when(call.method) {
      "setListener" -> {
        result.success(null)
      }
      "load" -> {
        val id = call.argument<Int>("id") ?: return result.error("1", "Missing ID", null)
        val adUnitId = call.argument<String>("adUnitId") ?: return result.error("1", "Missing AdUnit ID", null)

        val adRequestBuilder = AdRequest.Builder()
        val npa = call.argument<Boolean>("nonPersonalizedAds")
        if(npa == true) {
          val extras = Bundle()
          extras.putString("npa", "1")
          adRequestBuilder.addNetworkExtrasBundle(AdMobAdapter::class.java, extras)
        }

        val adChannel = MethodChannel(flutterPluginBinding.binaryMessenger, "admob_flutter/interstitial_$id")

        InterstitialAd.load(
          flutterPluginBinding.applicationContext,
          adUnitId,
          adRequestBuilder.build(),
          object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(interstitialAd: InterstitialAd) {
              allAds[id] = interstitialAd
              adChannel.invokeMethod("loaded", null)
              
              interstitialAd.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                  allAds[id] = null
                  adChannel.invokeMethod("closed", null)
                }
                override fun onAdFailedToShowFullScreenContent(adError: com.google.android.gms.ads.AdError) {
                  adChannel.invokeMethod("failedToLoad", hashMapOf("errorCode" to adError.code))
                }
                override fun onAdShowedFullScreenContent() {
                  adChannel.invokeMethod("opened", null)
                }
                override fun onAdClicked() {
                  adChannel.invokeMethod("clicked", null)
                }
                override fun onAdImpression() {
                  adChannel.invokeMethod("impression", null)
                }
              }
            }

            override fun onAdFailedToLoad(loadAdError: LoadAdError) {
              allAds[id] = null
              adChannel.invokeMethod("failedToLoad", hashMapOf("errorCode" to loadAdError.code))
            }
          }
        )
        result.success(null)
      }
      "isLoaded" -> {
        val id = call.argument<Int>("id")
        result.success(allAds[id] != null)
      }
      "show" -> {
        val id = call.argument<Int>("id")
        val ad = allAds[id]
        
        if (ad != null) {
          val currentActivity: Activity? = pluginInstance.activity
          if (currentActivity != null) {
             // Fixed runOnUiThread missing reference binding issue
             currentActivity.runOnUiThread {
                 ad.show(currentActivity)
             }
             result.success(null)
          } else {
             result.error("2", "Foreground activity context required for modern SDK show calls.", null)
          }
        } else {
          result.error("2", "Ad was not loaded yet", null)
        }
      }
      "dispose" -> {
        val id = call.argument<Int>("id")
        allAds.remove(id)
        result.success(null)
      }
      else -> result.notImplemented()
    }
  }
}