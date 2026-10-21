package com.mobwith.applovinmediation;

import static com.applovin.sdk.AppLovinSdkUtils.runOnUiThread;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import com.applovin.mediation.MaxAdFormat;
import com.applovin.mediation.adapter.MaxAdViewAdapter;
import com.applovin.mediation.adapter.MaxAdapterError;
import com.applovin.mediation.adapter.MaxAppOpenAdapter;
import com.applovin.mediation.adapter.MaxInterstitialAdapter;
import com.applovin.mediation.adapter.MaxNativeAdAdapter;
import com.applovin.mediation.adapter.MaxRewardedAdapter;
import com.applovin.mediation.adapter.MaxSignalProvider;
import com.applovin.mediation.adapter.listeners.MaxAdViewAdapterListener;
import com.applovin.mediation.adapter.listeners.MaxInterstitialAdapterListener;
import com.applovin.mediation.adapter.listeners.MaxNativeAdAdapterListener;
import com.applovin.mediation.adapter.listeners.MaxRewardedAdapterListener;
import com.applovin.mediation.adapter.listeners.MaxSignalCollectionListener;
import com.applovin.mediation.adapter.parameters.MaxAdapterInitializationParameters;
import com.applovin.mediation.adapter.parameters.MaxAdapterResponseParameters;
import com.applovin.mediation.adapter.parameters.MaxAdapterSignalCollectionParameters;
import com.applovin.mediation.adapters.MediationAdapterBase;
import com.applovin.mediation.nativeAds.MaxNativeAd;
import com.applovin.mediation.nativeAds.MaxNativeAdView;
import com.applovin.sdk.AppLovinSdk;
import com.applovin.sdk.AppLovinSdkUtils;
import com.mobwith.MobwithSDK;
import com.mobwith.manager.LogPrint;
import com.mobwith.manager.Utils;
import com.mobwith.sdk.CommonUtils;
import com.mobwith.sdk.InterstitialDialog;
import com.mobwith.sdk.Key;
import com.mobwith.sdk.MobwithBannerView;
import com.mobwith.sdk.MobwithNativeAdBridge;
import com.mobwith.sdk.MobwithRewardVideoDialog;
import com.mobwith.sdk.callback.iBannerCallback;
import com.mobwith.sdk.callback.iInterstitialCallback;
import com.mobwith.sdk.callback.iRewardAdsCallback;
import com.mobwith.sdk.models.AdDataModel;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ApplovinMediationAdapter extends MediationAdapterBase
        implements MaxSignalProvider, MaxInterstitialAdapter, MaxAppOpenAdapter, MaxRewardedAdapter, MaxAdViewAdapter, MaxNativeAdAdapter {

    private MobwithBannerView mobwithBannerView;
    private InterstitialDialog interstitialView;
    private MobwithRewardVideoDialog rewardView;
    private MobwithNativeAdBridge nativeAdBridge;
    private static final ExecutorService adExecutor = Executors.newSingleThreadExecutor();
    private Drawable pImage;
    private Drawable aLogo;

    public ApplovinMediationAdapter(AppLovinSdk appLovinSdk) {
        super(appLovinSdk);
    }

    @Override
    public void initialize(MaxAdapterInitializationParameters maxAdapterInitializationParameters, Activity activity, OnCompletionListener onCompletionListener) {
        activity.runOnUiThread(() -> {
            try {
                MobwithSDK.initSDK(activity);
                MobwithSDK.getInstance().setLogPrint(true);
                onCompletionListener.onCompletion(InitializationStatus.INITIALIZED_SUCCESS, "success");
            } catch (Exception e) {
                onCompletionListener.onCompletion(InitializationStatus.INITIALIZED_FAILURE, e.getLocalizedMessage());
            }
        });
    }

    @Override
    public String getSdkVersion() {
        return "1.1.1";
    }

    @Override
    public String getAdapterVersion() {
        return "1.1.1";
    }

    @Override
    public void onDestroy() {
        if (mobwithBannerView != null) {
            mobwithBannerView.setAdListener(null);
            mobwithBannerView = null;
        }

        if (interstitialView != null) {
            interstitialView.setAdListener(null);
            interstitialView = null;
        }

        if (rewardView != null) {
            rewardView.setAdListener(null);
            rewardView = null;
        }

        if (nativeAdBridge != null) {
            nativeAdBridge = null;
        }

        pImage = null;
        aLogo = null;
    }

    @Override
    public void loadAdViewAd(MaxAdapterResponseParameters maxAdapterResponseParameters, MaxAdFormat maxAdFormat, Activity activity, MaxAdViewAdapterListener maxAdViewAdapterListener) {
        String unitId = maxAdapterResponseParameters.getCustomParameters().getString("unitId");
        if (unitId != null) {
            mobwithBannerView = new MobwithBannerView(activity).setBannerUnitId(unitId).setInterval(0);
            int wPx = AppLovinSdkUtils.dpToPx(activity, maxAdFormat.getSize().getWidth());
            int hPx = AppLovinSdkUtils.dpToPx(activity, maxAdFormat.getSize().getHeight());
            mobwithBannerView.setLayoutParams(new FrameLayout.LayoutParams(wPx, hPx));
            mobwithBannerView.setAdListener(new iBannerCallback() {
                @Override
                public void onLoadedAdInfo(boolean b, String s) {
                    if (b) {
                        maxAdViewAdapterListener.onAdViewAdLoaded(mobwithBannerView);
                    } else {
                        maxAdViewAdapterListener.onAdViewAdLoadFailed(new MaxAdapterError(100, "NOT LOADED AD : " + s));
                    }
                }

                @Override
                public void onAdClicked() {
                    maxAdViewAdapterListener.onAdViewAdClicked();
                }
            });
            mobwithBannerView.loadAd();
        }
    }

    @Override
    public void loadNativeAd(MaxAdapterResponseParameters maxAdapterResponseParameters, Activity activity, MaxNativeAdAdapterListener maxNativeAdAdapterListener) {
        String unitId = maxAdapterResponseParameters.getCustomParameters().getString("unitId");
        if (unitId != null) {
            nativeAdBridge = new MobwithNativeAdBridge(activity, unitId, new MobwithNativeAdBridge.OnResultNativeAdBridge() {
                @Override
                public void onSuccess(AdDataModel adDataModel) {
                    try {
                        pImage = null;
                        aLogo = null;

                        if (adDataModel == null) {
                            maxNativeAdAdapterListener.onNativeAdLoadFailed(MaxAdapterError.NO_FILL);
                        } else {
                            adExecutor.execute(() -> {
                                Context appContext = activity.getApplicationContext();

                                if (adDataModel.getpImg() != null && !adDataModel.getpImg().isEmpty()) {
                                    pImage = loadDrawableFromUrl(appContext, adDataModel.getpImg());
                                }
                                if (adDataModel.getaLogoDefault() != null && !adDataModel.getaLogoDefault().isEmpty()) {
                                    aLogo = loadDrawableFromUrl(appContext, adDataModel.getaLogoDefault());
                                }

                                MaxNativeAd.Builder builder = new MaxNativeAd.Builder()
                                        .setAdFormat(MaxAdFormat.NATIVE)
                                        .setTitle(adDataModel.getaTitle())
                                        .setAdvertiser(adDataModel.getaNm())
                                        .setBody(adDataModel.getDesc())
                                        .setCallToAction(adDataModel.getCtaText());

                                if (pImage != null) {
                                    ImageView imageView = new ImageView(activity);
                                    imageView.setImageDrawable(pImage);
                                    builder.setMediaView(imageView);
                                }

                                if (aLogo != null) {
                                    builder.setIcon(new MaxNativeAd.MaxNativeAdImage(aLogo));
                                }

                                MaxNativeAd maxNativeAd = new MaxNativeAd(builder) {
                                    @Override
                                    public void prepareViewForInteraction(MaxNativeAdView maxNativeAdView) {
                                        super.prepareViewForInteraction(maxNativeAdView);
                                        maxNativeAdView.getMainView().setOnClickListener(new View.OnClickListener() {
                                            @Override
                                            public void onClick(View v) {
                                                if (adDataModel.getpUrl() != null) {
                                                    maxNativeAdAdapterListener.onNativeAdClicked();
                                                    CommonUtils.sendClickTrackersEvent(appContext, adDataModel);
                                                    Utils.getBrowserPackageName(activity, adDataModel.getpUrl(), false);
                                                }
                                            }
                                        });

                                        maxNativeAdView.getCallToActionButton().setOnClickListener(new View.OnClickListener() {
                                            @Override
                                            public void onClick(View v) {
                                                if (adDataModel.getpUrl() != null) {
                                                    maxNativeAdAdapterListener.onNativeAdClicked();
                                                    CommonUtils.sendClickTrackersEvent(appContext, adDataModel);
                                                    Utils.getBrowserPackageName(activity, adDataModel.getpUrl(), false);
                                                }
                                            }
                                        });
                                    }
                                };

                                new Handler(Looper.getMainLooper()).post(() -> {
                                    CommonUtils.sendImpressTrackersEvent(appContext, adDataModel);
                                    maxNativeAdAdapterListener.onNativeAdLoaded(
                                            maxNativeAd,
                                            new Bundle()
                                    );

                                });
                            });
                        }
                    } catch (Exception e) {
                        LogPrint.d("error : " + e.getLocalizedMessage());
                        maxNativeAdAdapterListener.onNativeAdLoadFailed(MaxAdapterError.INTERNAL_ERROR);
                    }

                }

                @Override
                public void onFailed(String s) {
                    LogPrint.d("onFailed : " + s);
                    maxNativeAdAdapterListener.onNativeAdLoadFailed(MaxAdapterError.INTERNAL_ERROR);
                }
            });

            nativeAdBridge.getNativeAdData();
        }
    }


    @Override
    public void loadInterstitialAd(MaxAdapterResponseParameters
                                           maxAdapterResponseParameters, Activity activity, MaxInterstitialAdapterListener
                                           maxInterstitialAdapterListener) {
        String unitId = maxAdapterResponseParameters.getCustomParameters().getString("unitId");
        if (unitId != null) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    interstitialView = new InterstitialDialog(activity);
                    interstitialView.setUnitId(unitId);
                    interstitialView.setAdListener(new iInterstitialCallback() {
                        @Override
                        public void onLoadedAdInfo(boolean b, String s) {
                            if (b) {
                                maxInterstitialAdapterListener.onInterstitialAdLoaded();
                            } else {
                                maxInterstitialAdapterListener.onInterstitialAdLoadFailed(new MaxAdapterError(200, s));
                            }
                        }

                        @Override
                        public void onClickEvent(Key.INTERSTITIAL_KEYCODE interstitialKeycode) {
                            if (interstitialKeycode == Key.INTERSTITIAL_KEYCODE.CLOSE_AD) {
                                maxInterstitialAdapterListener.onInterstitialAdHidden();
                            } else if (interstitialKeycode == Key.INTERSTITIAL_KEYCODE.ADCLICK) {
                                maxInterstitialAdapterListener.onInterstitialAdClicked();
                            }
                        }

                        @Override
                        public void onOpened() {
                            maxInterstitialAdapterListener.onInterstitialAdDisplayed();
                        }

                        @Override
                        public void onClosed() {
                            maxInterstitialAdapterListener.onInterstitialAdHidden();
                        }

                        @Override
                        public void onFailOpened() {

                        }
                    });
                    interstitialView.load();
                }
            });
        } else {
            maxInterstitialAdapterListener.onInterstitialAdLoadFailed(new MaxAdapterError(201, "NO UNIT ID"));
        }
    }

    @Override
    public void showInterstitialAd(MaxAdapterResponseParameters
                                           maxAdapterResponseParameters, Activity activity, MaxInterstitialAdapterListener
                                           maxInterstitialAdapterListener) {
        if (interstitialView != null) {
            if (interstitialView.isLoaded()) {
                maxInterstitialAdapterListener.onInterstitialAdDisplayed();
                interstitialView.show();
            } else {
                maxInterstitialAdapterListener.onInterstitialAdLoadFailed(new MaxAdapterError(202, "NOT LOADED"));
            }
        }
    }

    @Override
    public void loadRewardedAd(MaxAdapterResponseParameters
                                       maxAdapterResponseParameters, Activity activity, MaxRewardedAdapterListener
                                       maxRewardedAdapterListener) {
        String unitId = maxAdapterResponseParameters.getCustomParameters().getString("unitId");
        if (unitId != null) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    rewardView = new MobwithRewardVideoDialog(activity);
                    rewardView.setUnitId(unitId);
                    rewardView.setAdListener(new iRewardAdsCallback() {
                        @Override
                        public void onLoadedAdInfo(boolean b, String s) {
                            if (b) {
                                maxRewardedAdapterListener.onRewardedAdLoaded();
                            } else {
                                maxRewardedAdapterListener.onRewardedAdLoadFailed(new MaxAdapterError(200, s));
                            }
                        }

                        @Override
                        public void onAdClicked() {
                            maxRewardedAdapterListener.onRewardedAdClicked();
                        }

                        @Override
                        public void onOpened() {
                            maxRewardedAdapterListener.onRewardedAdDisplayed();
                        }

                        @Override
                        public void onFailOpened() {

                        }

                        @Override
                        public void onClosed() {
                            maxRewardedAdapterListener.onRewardedAdHidden();
                        }

                        @Override
                        public void onSkip() {

                        }

                        @Override
                        public void onReward() {
                            maxRewardedAdapterListener.onUserRewarded(getReward());
                        }
                    });
                    rewardView.load();
                }
            });
        } else {
            maxRewardedAdapterListener.onRewardedAdLoadFailed(new MaxAdapterError(201, "NO UNIT ID"));
        }
    }

    @Override
    public void showRewardedAd(MaxAdapterResponseParameters
                                       maxAdapterResponseParameters, Activity activity, MaxRewardedAdapterListener
                                       maxRewardedAdapterListener) {
        if (rewardView != null) {
            if (rewardView.isLoaded()) {
                maxRewardedAdapterListener.onRewardedAdDisplayed();
                rewardView.show();
            } else {
                maxRewardedAdapterListener.onRewardedAdLoadFailed(new MaxAdapterError(202, "NOT LOADED"));
            }
        }
    }

    @Override
    public void collectSignal(MaxAdapterSignalCollectionParameters
                                      maxAdapterSignalCollectionParameters, Activity activity, MaxSignalCollectionListener
                                      maxSignalCollectionListener) {}

    public Drawable loadDrawableFromUrl(Context context, String imageUrl) {
        try {
            URL url = new URL(imageUrl);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setDoInput(true);
            connection.connect();

            InputStream inputStream = connection.getInputStream();
            Bitmap bitmap = BitmapFactory.decodeStream(inputStream);

            return new BitmapDrawable(context.getResources(), bitmap);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
}
