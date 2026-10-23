package com.mobwith.applovinmediation;

import static com.applovin.sdk.AppLovinSdkUtils.runOnUiThread;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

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
import com.mobwith.adapters.AdapterObject;
import com.mobwith.adapters.JsonAdapter;
import com.mobwith.adapters.VideoAdapter;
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

import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ApplovinMediationAdapter extends MediationAdapterBase
        implements MaxSignalProvider, MaxInterstitialAdapter, MaxAppOpenAdapter, MaxRewardedAdapter, MaxAdViewAdapter, MaxNativeAdAdapter {

    private static final String VERSION = "1.1.1";

    /** MAX 대시보드에서 커스텀 파라미터로 내려오는 모비위드 광고 단위 키. */
    private static final String KEY_UNIT_ID = "unitId";

    private static final int ERROR_NOT_LOADED_AD = 100;
    private static final int ERROR_LOAD_FAILED = 200;
    private static final int ERROR_NO_UNIT_ID = 201;
    private static final int ERROR_NOT_LOADED = 202;

    private static final int IMAGE_TIMEOUT_MS = 5000;

    /** 동영상 네이티브 광고 좌측 하단 음소거 버튼 크기와 여백(dp). */
    private static final int MUTE_BUTTON_SIZE_DP = 32;
    private static final int MUTE_BUTTON_MARGIN_DP = 8;

    /** 네이티브 광고 파싱과 이미지 다운로드는 네트워크를 타므로 메인 스레드 밖에서 처리한다. */
    private static final ExecutorService adExecutor = Executors.newSingleThreadExecutor();

    private MobwithBannerView mobwithBannerView;
    private InterstitialDialog interstitialView;
    private MobwithRewardVideoDialog rewardView;
    private MobwithNativeAdBridge nativeAdBridge;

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
        return VERSION;
    }

    @Override
    public String getAdapterVersion() {
        return VERSION;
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

        nativeAdBridge = null;
    }

    // region 배너

    @Override
    public void loadAdViewAd(MaxAdapterResponseParameters maxAdapterResponseParameters, MaxAdFormat maxAdFormat, Activity activity, MaxAdViewAdapterListener maxAdViewAdapterListener) {
        String unitId = getUnitId(maxAdapterResponseParameters);
        if (unitId == null) {
            maxAdViewAdapterListener.onAdViewAdLoadFailed(new MaxAdapterError(ERROR_NO_UNIT_ID, "NO UNIT ID"));
            return;
        }

        mobwithBannerView = new MobwithBannerView(activity).setBannerUnitId(unitId).setInterval(0);
        mobwithBannerView.setLayoutParams(new FrameLayout.LayoutParams(
                AppLovinSdkUtils.dpToPx(activity, maxAdFormat.getSize().getWidth()),
                AppLovinSdkUtils.dpToPx(activity, maxAdFormat.getSize().getHeight())));
        mobwithBannerView.setAdListener(new iBannerCallback() {
            @Override
            public void onLoadedAdInfo(boolean isLoaded, String message) {
                if (isLoaded) {
                    maxAdViewAdapterListener.onAdViewAdLoaded(mobwithBannerView);
                } else {
                    maxAdViewAdapterListener.onAdViewAdLoadFailed(new MaxAdapterError(ERROR_NOT_LOADED_AD, "NOT LOADED AD : " + message));
                }
            }

            @Override
            public void onAdClicked() {
                maxAdViewAdapterListener.onAdViewAdClicked();
            }
        });
        mobwithBannerView.loadAd();
    }

    // endregion

    // region 네이티브

    @Override
    public void loadNativeAd(MaxAdapterResponseParameters maxAdapterResponseParameters, Activity activity, MaxNativeAdAdapterListener maxNativeAdAdapterListener) {
        String unitId = getUnitId(maxAdapterResponseParameters);
        if (unitId == null) {
            maxNativeAdAdapterListener.onNativeAdLoadFailed(new MaxAdapterError(ERROR_NO_UNIT_ID, "NO UNIT ID"));
            return;
        }

        nativeAdBridge = new MobwithNativeAdBridge(activity, unitId, new MobwithNativeAdBridge.OnResultNativeAdBridge() {
            @Override
            public void onSuccess(AdapterObject adapterObject) {
                if (!hasAdData(adapterObject)) {
                    maxNativeAdAdapterListener.onNativeAdLoadFailed(MaxAdapterError.NO_FILL);
                } else if (adapterObject instanceof JsonAdapter) {
                    adExecutor.execute(() -> loadImageNativeAd(adapterObject, activity, maxNativeAdAdapterListener));
                } else if (adapterObject instanceof VideoAdapter) {
                    adExecutor.execute(() -> loadVideoNativeAd((VideoAdapter) adapterObject, activity, maxNativeAdAdapterListener));
                } else {
                    maxNativeAdAdapterListener.onNativeAdLoadFailed(MaxAdapterError.NO_FILL);
                }
            }

            @Override
            public void onFailed(String message) {
                LogPrint.d("onFailed : " + message);
                maxNativeAdAdapterListener.onNativeAdLoadFailed(MaxAdapterError.INTERNAL_ERROR);
            }
        });

        nativeAdBridge.getNativeAdData();
    }

    /** 이미지 네이티브 광고. {@link #adExecutor} 에서 호출된다. */
    private void loadImageNativeAd(AdapterObject adapterObject, Activity activity, MaxNativeAdAdapterListener listener) {
        Context appContext = activity.getApplicationContext();

        try {
            JSONObject adData = firstAdData(adapterObject);
            LogPrint.d("adData : " + adData);
            AdDataModel adDataModel = new AdDataModel(adData);

            MaxNativeAd.Builder builder = newNativeAdBuilder(adDataModel);

            Drawable mainImage = loadDrawableFromUrl(appContext, adDataModel.getpImg());
            if (mainImage != null) {
                ImageView imageView = new ImageView(activity);
                imageView.setImageDrawable(mainImage);
                builder.setMediaView(imageView);
            }
            setIcon(builder, appContext, adDataModel);

            MaxNativeAd maxNativeAd = new MaxNativeAd(builder) {
                @Override
                public void prepareViewForInteraction(MaxNativeAdView maxNativeAdView) {
                    super.prepareViewForInteraction(maxNativeAdView);

                    View.OnClickListener clickListener = v -> openLandingPage(activity, adDataModel, listener);
                    maxNativeAdView.getMainView().setOnClickListener(clickListener);
                    maxNativeAdView.getCallToActionButton().setOnClickListener(clickListener);
                }
            };

            runOnUiThread(() -> {
                CommonUtils.sendImpressTrackersEvent(appContext, adDataModel);
                listener.onNativeAdLoaded(maxNativeAd, new Bundle());
            });
        } catch (Exception e) {
            LogPrint.d("error : " + e.getLocalizedMessage());
            listener.onNativeAdLoadFailed(MaxAdapterError.INTERNAL_ERROR);
        }
    }

    /** 동영상 네이티브 광고. {@link #adExecutor} 에서 호출된다. */
    private void loadVideoNativeAd(VideoAdapter videoAdapter, Activity activity, MaxNativeAdAdapterListener listener) {
        Context appContext = activity.getApplicationContext();

        try {
            JSONObject adData = firstAdData(videoAdapter);
            AdDataModel adDataModel = new AdDataModel(adData);

            // 재생 준비 콜백은 메인 스레드로 올라올 수 있어 아이콘은 이 스레드에서 미리 받아 둔다.
            Drawable icon = loadDrawableFromUrl(appContext, adDataModel.getaLogoDefault());

            VideoAdapter.OnVideoListener videoListener = isReady -> {
                if (!isReady) {
                    listener.onNativeAdLoadFailed(MaxAdapterError.INTERNAL_ERROR);
                    return;
                }

                destroyVideoAdOnActivityDestroy(activity, videoAdapter);

                if (videoAdapter.isLoaded()) {
                    videoAdapter.setLoop(true);
                    // 소리는 사용자가 켜기 전까지 나가지 않는다.
                    videoAdapter.setMuteMode(true);
                    videoAdapter.playVideo();
                }

                View videoView = (View) videoAdapter.getAdView();

                MaxNativeAd.Builder builder = newNativeVideoAdBuilder(activity)
                        .setMediaView(videoView == null ? null : wrapWithMuteButton(activity, videoView, videoAdapter));
                if (icon != null) {
                    builder.setIcon(new MaxNativeAd.MaxNativeAdImage(icon));
                }

                MaxNativeAd maxNativeAd = new MaxNativeAd(builder) {
                    @Override
                    public void prepareViewForInteraction(MaxNativeAdView maxNativeAdView) {
                        super.prepareViewForInteraction(maxNativeAdView);

                        // 가려지거나 앱이 백그라운드로 내려가면 멈추고, 다시 보이면 이어서 재생한다.
                        if (videoView != null) {
                            VideoPlaybackController.attach(videoView, videoAdapter, activity);
                        }

                        maxNativeAdView.getMainView().addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                            @Override
                            public void onViewAttachedToWindow(View v) {
                            }

                            @Override
                            public void onViewDetachedFromWindow(View v) {
                                videoAdapter.destroy();
                            }
                        });

                        View.OnClickListener clickListener = v -> {
                            videoAdapter.performAdClick();
                            listener.onNativeAdClicked();
                        };
                        maxNativeAdView.getMainView().setOnClickListener(clickListener);
                        maxNativeAdView.getCallToActionButton().setOnClickListener(clickListener);
                    }
                };

                runOnUiThread(() -> listener.onNativeAdLoaded(maxNativeAd, new Bundle()));
            };

            String videoAd = adData.optString("videoAd");
            if (!videoAd.isEmpty()) {
                videoAdapter.initVideoAd(videoAd, adData.optString("pUrl"), videoListener);
            } else {
                videoAdapter.initVastVideo(adData.optString("custom10"), videoListener);
            }
        } catch (Exception e) {
            LogPrint.d("error : " + e.getLocalizedMessage());
            listener.onNativeAdLoadFailed(MaxAdapterError.INTERNAL_ERROR);
        }
    }

    private static boolean hasAdData(AdapterObject adapterObject) {
        return adapterObject != null
                && adapterObject.getAdData() != null
                && adapterObject.getAdData().jsonData != null
                && !adapterObject.getAdData().jsonData.isEmpty();
    }

    /** 응답 JSON 의 {@code data.data[0]} 이 실제 광고 한 건이다. */
    private static JSONObject firstAdData(AdapterObject adapterObject) throws Exception {
        return new JSONObject(adapterObject.getAdData().jsonData)
                .getJSONObject("data")
                .getJSONArray("data")
                .getJSONObject(0);
    }

    private static MaxNativeAd.Builder newNativeAdBuilder(AdDataModel adDataModel) {
        return new MaxNativeAd.Builder()
                .setAdFormat(MaxAdFormat.NATIVE)
                .setTitle(resolveTitle(adDataModel))
                .setBody(resolveBody(adDataModel))
                .setCallToAction(adDataModel.getCtaText());
    }

    /** 동영상 네이티브는 광고 응답에 문구가 내려오지 않아 기본 문구를 쓴다. */
    private static MaxNativeAd.Builder newNativeVideoAdBuilder(Context context) {
        return new MaxNativeAd.Builder()
                .setAdFormat(MaxAdFormat.NATIVE)
                .setTitle(context.getString(R.string.mobwith_native_default_title))
                .setBody(context.getString(R.string.mobwith_native_default_body))
                .setCallToAction(context.getString(R.string.mobwith_native_default_cta));
    }

    private static String resolveTitle(AdDataModel adDataModel) {
        return firstNonEmpty(adDataModel.getpNm(), adDataModel.getaDesc1(), adDataModel.getaDesc2());
    }

    /** 가격이 있으면 가격을, 없으면 설명 문구를 본문으로 쓴다. */
    private static String resolveBody(AdDataModel adDataModel) {
        return firstNonEmpty(
                adDataModel.getCustom03(),
                CommonUtils.getCommaNumeric(adDataModel.getpPrice()),
                adDataModel.getaDesc3(),
                adDataModel.getaDesc2(),
                adDataModel.getaDesc1(),
                adDataModel.getDesc());
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.isEmpty()) {
                return value;
            }
        }
        return "";
    }

    private static void setIcon(MaxNativeAd.Builder builder, Context context, AdDataModel adDataModel) {
        Drawable icon = loadDrawableFromUrl(context, adDataModel.getaLogoDefault());
        if (icon != null) {
            builder.setIcon(new MaxNativeAd.MaxNativeAdImage(icon));
        }
    }

    private static void openLandingPage(Activity activity, AdDataModel adDataModel, MaxNativeAdAdapterListener listener) {
        if (adDataModel.getpUrl() == null) {
            return;
        }

        listener.onNativeAdClicked();
        CommonUtils.sendClickTrackersEvent(activity.getApplicationContext(), adDataModel);
        Utils.getBrowserPackageName(activity, adDataModel.getpUrl(), null);
    }

    /**
     * 동영상 위 좌측 하단에 음소거 토글 버튼을 올린 미디어 뷰를 만든다.
     * 버튼이 클릭을 가져가므로 음소거 조작이 광고 클릭으로 이어지지 않는다.
     */
    private static View wrapWithMuteButton(Context context, View videoView, VideoAdapter videoAdapter) {
        FrameLayout mediaView = new FrameLayout(context);
        mediaView.addView(videoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView muteButton = new ImageView(context);
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.BOTTOM);
        int margin = AppLovinSdkUtils.dpToPx(context, MUTE_BUTTON_MARGIN_DP);
        layoutParams.setMargins(margin, margin, margin, margin);
        muteButton.setLayoutParams(layoutParams);
        muteButton.setScaleType(ImageView.ScaleType.FIT_CENTER);
        muteButton.setOnClickListener(v -> applySoundState(muteButton, videoAdapter, !muteButton.isSelected()));

        // 시작은 음소거.
        applySoundState(muteButton, videoAdapter, false);

        mediaView.addView(muteButton);
        return mediaView;
    }

    /** 소리 상태는 버튼의 {@code selected} 로 들고 있는다. */
    private static void applySoundState(ImageView muteButton, VideoAdapter videoAdapter, boolean soundOn) {
        muteButton.setSelected(soundOn);
        muteButton.setImageResource(soundOn
                ? com.mobwith.sdk.R.drawable.mobwith_sound_on
                : com.mobwith.sdk.R.drawable.mobwith_sound_off);

        // setVolume 은 재생 중인 소리를, setMuteMode 는 다시 재생할 때 적용될 상태를 바꾼다.
        videoAdapter.setVolume(soundOn);
        videoAdapter.setMuteMode(!soundOn);
    }

    /** 광고 뷰가 떼어지지 않은 채 화면이 사라지는 경우에 대비한 플레이어 정리. */
    private static void destroyVideoAdOnActivityDestroy(Activity activity, VideoAdapter videoAdapter) {
        if (!(activity instanceof LifecycleOwner)) {
            return;
        }

        ((LifecycleOwner) activity).getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onDestroy(@NonNull LifecycleOwner owner) {
                owner.getLifecycle().removeObserver(this);
                videoAdapter.destroy();
            }
        });
    }

    // endregion

    // region 전면

    @Override
    public void loadInterstitialAd(MaxAdapterResponseParameters maxAdapterResponseParameters, Activity activity, MaxInterstitialAdapterListener maxInterstitialAdapterListener) {
        String unitId = getUnitId(maxAdapterResponseParameters);
        if (unitId == null) {
            maxInterstitialAdapterListener.onInterstitialAdLoadFailed(new MaxAdapterError(ERROR_NO_UNIT_ID, "NO UNIT ID"));
            return;
        }

        runOnUiThread(() -> {
            interstitialView = new InterstitialDialog(activity);
            interstitialView.setUnitId(unitId);
            interstitialView.setAdListener(new iInterstitialCallback() {
                @Override
                public void onLoadedAdInfo(boolean isLoaded, String message) {
                    if (isLoaded) {
                        maxInterstitialAdapterListener.onInterstitialAdLoaded();
                    } else {
                        maxInterstitialAdapterListener.onInterstitialAdLoadFailed(new MaxAdapterError(ERROR_LOAD_FAILED, message));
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
        });
    }

    @Override
    public void showInterstitialAd(MaxAdapterResponseParameters maxAdapterResponseParameters, Activity activity, MaxInterstitialAdapterListener maxInterstitialAdapterListener) {
        if (interstitialView == null || !interstitialView.isLoaded()) {
            maxInterstitialAdapterListener.onInterstitialAdLoadFailed(new MaxAdapterError(ERROR_NOT_LOADED, "NOT LOADED"));
            return;
        }

        maxInterstitialAdapterListener.onInterstitialAdDisplayed();
        interstitialView.show();
    }

    // endregion

    // region 보상형

    @Override
    public void loadRewardedAd(MaxAdapterResponseParameters maxAdapterResponseParameters, Activity activity, MaxRewardedAdapterListener maxRewardedAdapterListener) {
        String unitId = getUnitId(maxAdapterResponseParameters);
        if (unitId == null) {
            maxRewardedAdapterListener.onRewardedAdLoadFailed(new MaxAdapterError(ERROR_NO_UNIT_ID, "NO UNIT ID"));
            return;
        }

        runOnUiThread(() -> {
            rewardView = new MobwithRewardVideoDialog(activity);
            rewardView.setUnitId(unitId);
            rewardView.setAdListener(new iRewardAdsCallback() {
                @Override
                public void onLoadedAdInfo(boolean isLoaded, String message) {
                    if (isLoaded) {
                        maxRewardedAdapterListener.onRewardedAdLoaded();
                    } else {
                        maxRewardedAdapterListener.onRewardedAdLoadFailed(new MaxAdapterError(ERROR_LOAD_FAILED, message));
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
        });
    }

    @Override
    public void showRewardedAd(MaxAdapterResponseParameters maxAdapterResponseParameters, Activity activity, MaxRewardedAdapterListener maxRewardedAdapterListener) {
        if (rewardView == null || !rewardView.isLoaded()) {
            maxRewardedAdapterListener.onRewardedAdLoadFailed(new MaxAdapterError(ERROR_NOT_LOADED, "NOT LOADED"));
            return;
        }

        maxRewardedAdapterListener.onRewardedAdDisplayed();
        rewardView.show();
    }

    // endregion

    @Override
    public void collectSignal(MaxAdapterSignalCollectionParameters maxAdapterSignalCollectionParameters, Activity activity, MaxSignalCollectionListener maxSignalCollectionListener) {
    }

    private static String getUnitId(MaxAdapterResponseParameters maxAdapterResponseParameters) {
        return maxAdapterResponseParameters.getCustomParameters().getString(KEY_UNIT_ID);
    }

    /**
     * 광고 응답의 이미지 주소는 {@code //img.example.com/a.png} 처럼 스킴이 빠져 있거나 {@code http} 로 내려온다.
     * 평문 HTTP 는 Android 9 부터 기본으로 막혀 아이콘·이미지가 빈 칸으로 남으므로 https 로 맞춘다.
     */
    private static String toHttpsUrl(String imageUrl) {
        String trimmed = imageUrl.trim();

        if (trimmed.startsWith("//")) {
            return "https:" + trimmed;
        }
        if (trimmed.startsWith("http://")) {
            return "https://" + trimmed.substring("http://".length());
        }
        return trimmed;
    }

    /** 네트워크를 타므로 메인 스레드에서 호출하면 안 된다. 실패하면 {@code null} 을 돌려준다. */
    private static Drawable loadDrawableFromUrl(Context context, String imageUrl) {
        if (imageUrl == null || imageUrl.isEmpty()) {
            return null;
        }

        HttpURLConnection connection = null;
        try {
            URL url = new URL(toHttpsUrl(imageUrl));
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(IMAGE_TIMEOUT_MS);
            connection.setReadTimeout(IMAGE_TIMEOUT_MS);
            connection.setDoInput(true);
            connection.connect();

            try (InputStream inputStream = connection.getInputStream()) {
                Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
                return bitmap == null ? null : new BitmapDrawable(context.getResources(), bitmap);
            }
        } catch (Exception e) {
            LogPrint.d("image load error : " + e.getLocalizedMessage());
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
