package com.codewiththiru.ads.provider.admob

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.codewiththiru.ads.api.AdType
import com.codewiththiru.ads.api.AdsEnvironment
import com.codewiththiru.ads.config.AdsConfig
import com.codewiththiru.ads.provider.AdLoadResult
import com.codewiththiru.ads.provider.AdShowResult
import com.codewiththiru.ads.provider.AdsProvider
import com.codewiththiru.ads.provider.admob.loader.AdMobAppOpenLoader
import com.codewiththiru.ads.provider.admob.loader.AdMobBannerLoader
import com.codewiththiru.ads.provider.admob.loader.AdMobInterstitialLoader
import com.codewiththiru.ads.provider.admob.loader.AdMobNativeLoader
import com.codewiththiru.ads.provider.admob.loader.AdMobRewardedInterstitialLoader
import com.codewiththiru.ads.provider.admob.loader.AdMobRewardedLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.MobileAds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * AdMob implementation of [AdsProvider]. Orchestrates loading and showing via specific format loaders.
 */
class AdMobAdsProvider(
    context: Context,
    private val environment: AdsEnvironment,
    private val config: AdsConfig,
) : AdsProvider {
    private val appContext = context.applicationContext ?: context
    private val interstitialLoader = AdMobInterstitialLoader(appContext)
    private val rewardedLoader = AdMobRewardedLoader(appContext)
    private val appOpenLoader = AdMobAppOpenLoader(appContext)
    private val bannerLoader = AdMobBannerLoader(appContext)
    private val nativeLoader = AdMobNativeLoader(appContext)
    private val rewardedInterstitialLoader = AdMobRewardedInterstitialLoader(appContext)

    override suspend fun initialize() {
        try {
            val appInfo =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    appContext.packageManager.getApplicationInfo(
                        appContext.packageName,
                        PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong()),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    appContext.packageManager.getApplicationInfo(
                        appContext.packageName,
                        PackageManager.GET_META_DATA,
                    )
                }
            val appId = appInfo.metaData?.getString("com.google.android.gms.ads.APPLICATION_ID")
            if (appId.isNullOrEmpty()) {
                Log.e(
                    "CWT_PLATFORM",
                    "AdMob initialization skipped: 'com.google.android.gms.ads.APPLICATION_ID' metadata tag is missing or empty in AndroidManifest.xml",
                )
                return
            }

            if (environment.isTestEnvironment || config.testMode) {
                val requestConfiguration =
                    MobileAds
                        .getRequestConfiguration()
                        .toBuilder()
                        .setTestDeviceIds(listOf(AdRequest.DEVICE_ID_EMULATOR))
                        .build()
                MobileAds.setRequestConfiguration(requestConfiguration)
            }

            suspendCancellableCoroutine<Unit> { continuation ->
                MobileAds.initialize(appContext) {
                    if (continuation.isActive) {
                        continuation.resume(Unit)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("CWT_PLATFORM", "Failed to initialize MobileAds SDK gracefully", e)
        }
    }

    override suspend fun load(adType: AdType, adUnitId: String): AdLoadResult {
        return when (adType) {
            AdType.Interstitial -> interstitialLoader.load(adUnitId)
            AdType.Rewarded -> rewardedLoader.load(adUnitId)
            AdType.AppOpen -> appOpenLoader.load(adUnitId)
            AdType.Banner, AdType.AdaptiveBanner -> bannerLoader.load(adUnitId)
            AdType.Native -> nativeLoader.load(adUnitId)
            AdType.RewardedInterstitial -> rewardedInterstitialLoader.load(adUnitId)
        }
    }

    override suspend fun show(adType: AdType, activity: Activity): AdShowResult {
        return when (adType) {
            AdType.Interstitial -> interstitialLoader.show(activity)
            AdType.Rewarded -> rewardedLoader.show(activity)
            AdType.AppOpen -> appOpenLoader.show(activity)
            AdType.Banner, AdType.AdaptiveBanner -> bannerLoader.show(activity)
            AdType.Native -> nativeLoader.show(activity)
            AdType.RewardedInterstitial -> rewardedInterstitialLoader.show(activity)
        }
    }

    override fun destroy(adType: AdType) {
        when (adType) {
            AdType.Interstitial -> interstitialLoader.destroy()
            AdType.Rewarded -> rewardedLoader.destroy()
            AdType.AppOpen -> appOpenLoader.destroy()
            AdType.Banner, AdType.AdaptiveBanner -> bannerLoader.destroy()
            AdType.Native -> nativeLoader.destroy()
            AdType.RewardedInterstitial -> rewardedInterstitialLoader.destroy()
        }
    }
}
