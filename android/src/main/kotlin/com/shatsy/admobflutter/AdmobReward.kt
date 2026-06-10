package com.shatsy.admobflutter

import android.os.Bundle
import android.app.Activity
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

class AdmobReward(
  private val flutterPluginBinding: FlutterPlugin.FlutterPluginBinding,
  private val pluginInstance: AdmobFlutterPlugin
): MethodChannel.MethodCallHandler {
  
  companion object {
    val allAds: MutableMap<Int, RewardedAd?> = mutableMapOf()
  }

  override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
    when(call.method) {
      "setListener" -> {
        result.success(null)
      }
      "load" -> {
        val id = call.argument<Int>("id") ?: return result.error("1", "Missing ID", null)
        val adUnitId = call.argument<String>("adUnitId") ?: return result.error("1", "Missing AdUnit ID", null)
        val userId = call.argument<String?>("userId")
        val customData = call.argument<String?>("customData")

        val adRequestBuilder = AdRequest.Builder()
        val npa = call.argument<Boolean>("nonPersonalizedAds")
        if(npa == true) {
          val extras = Bundle()
          extras.putString("npa", "1")
          adRequestBuilder.addNetworkExtrasBundle(AdMobAdapter::class.java, extras)
        }

        val adChannel = MethodChannel(flutterPluginBinding.binaryMessenger, "admob_flutter/reward_$id")

        RewardedAd.load(
          flutterPluginBinding.applicationContext,
          adUnitId,
          adRequestBuilder.build(),
          object : RewardedAdLoadCallback() {
            override fun onAdLoaded(rewardedAd: RewardedAd) {
              allAds[id] = rewardedAd
              adChannel.invokeMethod("loaded", null)

              if (userId != null || customData != null) {
                 val options = com.google.android.gms.ads.rewarded.ServerSideVerificationOptions.Builder()
                 if (userId != null) options.setUserId(userId)
                 if (customData != null) options.setCustomData(customData)
                 rewardedAd.setServerSideVerificationOptions(options.build())
              }

              rewardedAd.fullScreenContentCallback = object : FullScreenContentCallback() {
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
        val adChannel = MethodChannel(flutterPluginBinding.binaryMessenger, "admob_flutter/reward_$id")

        if (ad != null) {
          // Changed pluginInstance.getActivityContext() to pluginInstance.activity
          var currentActivity: Activity? = pluginInstance.activity
          
          // Fallback if ActivityAware hasn't populated yet
          if (currentActivity == null) {
             val appContext = flutterPluginBinding.applicationContext
             if (appContext is Activity) {
                 currentActivity = appContext
             }
          }
          
          if (currentActivity != null) {
            currentActivity.runOnUiThread {
              ad.show(currentActivity) { rewardItem ->
                adChannel.invokeMethod("rewarded", hashMapOf(
                  "type" to rewardItem.type,
                  "amount" to rewardItem.amount
                ))
              }
            }
            result.success(null)
          } else {
            result.error("2", "Activity context is still warming up. Try calling show again shortly.", null)
          }
        } else {
          result.error("2", "Ad not ready or loaded yet.", null)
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