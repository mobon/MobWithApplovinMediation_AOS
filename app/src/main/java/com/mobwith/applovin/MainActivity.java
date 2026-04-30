package com.enliple.mobon.admin;

import android.app.Activity;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.applovin.mediation.MaxAd;
import com.applovin.mediation.MaxAdViewAdListener;
import com.applovin.mediation.MaxError;
import com.applovin.mediation.MaxReward;
import com.applovin.mediation.MaxRewardedAdListener;
import com.applovin.mediation.ads.MaxAdView;
import com.applovin.mediation.ads.MaxInterstitialAd;
import com.applovin.mediation.ads.MaxRewardedAd;
import com.applovin.mediation.nativeAds.MaxNativeAdListener;
import com.applovin.mediation.nativeAds.MaxNativeAdLoader;
import com.applovin.mediation.nativeAds.MaxNativeAdView;
import com.applovin.mediation.nativeAds.MaxNativeAdViewBinder;
import com.applovin.sdk.AppLovinMediationProvider;
import com.applovin.sdk.AppLovinSdk;
import com.applovin.sdk.AppLovinSdkConfiguration;
import com.applovin.sdk.AppLovinSdkInitializationConfiguration;
import com.enliple.mobon.admin.databinding.ActivityMainBinding;


public class MainActivity extends com.enliple.mobon.admin.BaseActivity<ActivityMainBinding> {

    private MaxAdView bannerView;
    private MaxInterstitialAd interstitialAd;
    private MaxRewardedAd rewardedAd;
    private MaxNativeAdView nativeAdView;
    private MaxNativeAdLoader nativeAdLoader;


    private MaxAdViewAdListener interstitialAdListener = new MaxAdViewAdListener() {
        @Override
        public void onAdExpanded(@NonNull MaxAd maxAd) {

        }

        @Override
        public void onAdCollapsed(@NonNull MaxAd maxAd) {

        }

        @Override
        public void onAdLoaded(@NonNull MaxAd maxAd) {
            Toast.makeText(MainActivity.this, "전면 광고 로드 성공", Toast.LENGTH_SHORT).show();
        }

        @Override
        public void onAdDisplayed(@NonNull MaxAd maxAd) {

        }

        @Override
        public void onAdHidden(@NonNull MaxAd maxAd) {

        }

        @Override
        public void onAdClicked(@NonNull MaxAd maxAd) {
            Toast.makeText(MainActivity.this, "광고 클릭", Toast.LENGTH_SHORT).show();
        }

        @Override
        public void onAdLoadFailed(@NonNull String s, @NonNull MaxError maxError) {
            Toast.makeText(MainActivity.this, "광고 로드 실패", Toast.LENGTH_SHORT).show();
        }

        @Override
        public void onAdDisplayFailed(@NonNull MaxAd maxAd, @NonNull MaxError maxError) {

        }
    };

    private MaxRewardedAdListener rewardedAdListener = new MaxRewardedAdListener() {
        @Override
        public void onUserRewarded(@NonNull MaxAd maxAd, @NonNull MaxReward maxReward) {
            Toast.makeText(MainActivity.this, "리워드 지급 : " + maxReward.getAmount(), Toast.LENGTH_SHORT).show();
        }

        @Override
        public void onAdLoaded(@NonNull MaxAd maxAd) {
            Toast.makeText(MainActivity.this, "리워드 광고 로드 성공", Toast.LENGTH_SHORT).show();
        }

        @Override
        public void onAdDisplayed(@NonNull MaxAd maxAd) {

        }

        @Override
        public void onAdHidden(@NonNull MaxAd maxAd) {

        }

        @Override
        public void onAdClicked(@NonNull MaxAd maxAd) {
            Toast.makeText(MainActivity.this, "광고 클릭", Toast.LENGTH_SHORT).show();
        }

        @Override
        public void onAdLoadFailed(@NonNull String s, @NonNull MaxError maxError) {
            Toast.makeText(MainActivity.this, "광고 로드 실패", Toast.LENGTH_SHORT).show();
        }

        @Override
        public void onAdDisplayFailed(@NonNull MaxAd maxAd, @NonNull MaxError maxError) {

        }
    };

    @Override
    protected int getLayoutResId() {
        return R.layout.activity_main;
    }

    @Override
    protected void initView() {
        binding.btnBanner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                binding.adContainer.removeAllViews();
                binding.adContainer.addView(bannerView);
                bannerView.loadAd();
            }
        });

        binding.btnInterstitial.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (interstitialAd != null) {
                    if (interstitialAd.isReady()) {
                        interstitialAd.showAd(MainActivity.this);
                    } else {
                        interstitialAd.loadAd();
                    }
                }
            }
        });

        binding.btnReward.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (rewardedAd != null) {
                    if (rewardedAd.isReady()) {
                        rewardedAd.showAd(MainActivity.this);
                    } else {
                        rewardedAd.loadAd();
                    }
                }
            }
        });

        binding.btnNative.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                nativeAdLoader.loadAd(nativeAdView);
            }
        });
    }

    @Override
    protected void initData() {
        initApplovinSDK(this, "a8n9RgSlDrWTnHuspf5wUDRnwmKHeBtapwkKJkiTxkkRfEF9glHtSRCnEGOx_CMvGvCo05ZxeVV4zQRQdsp7uc");
    }

    private void initNativeAd() {
        MaxNativeAdViewBinder binder = new MaxNativeAdViewBinder.Builder(R.layout.native_custom_ad_view)
                .setTitleTextViewId(R.id.title_text_view)
                .setBodyTextViewId(R.id.body_text_view)
                .setAdvertiserTextViewId(R.id.advertiser_text_view)
                .setIconImageViewId(R.id.icon_image_view)
                .setMediaContentViewGroupId(R.id.media_view_container)
                .setOptionsContentViewGroupId(R.id.options_view)
                .setStarRatingContentViewGroupId(R.id.star_rating_view)
                .setCallToActionButtonId(R.id.cta_button)
                .build();

        nativeAdView = new MaxNativeAdView(binder, this);

        nativeAdLoader = new MaxNativeAdLoader("102b2047e2ef11ed");
        nativeAdLoader.setNativeAdListener(new MaxNativeAdListener() {
                    @Override
                    public void onNativeAdLoaded(@Nullable MaxNativeAdView maxNativeAdView, @NonNull MaxAd maxAd) {
                        super.onNativeAdLoaded(maxNativeAdView, maxAd);
                        Log.d("asdfgg","onNativeAdLoaded");
                        binding.adContainer.removeAllViews();
                        binding.adContainer.addView(maxNativeAdView);
                    }

                    @Override
                    public void onNativeAdLoadFailed(@NonNull String s, @NonNull MaxError maxError) {
                        super.onNativeAdLoadFailed(s, maxError);
                        Toast.makeText(MainActivity.this, "네이티브 광고 로드 실패 : " + maxError.getMessage(), Toast.LENGTH_SHORT).show();
                        Log.d("asdfgg","onNativeAdLoadFailed : " + maxError.getMessage());
                    }

                    @Override
                    public void onNativeAdClicked(@NonNull MaxAd maxAd) {
                        super.onNativeAdClicked(maxAd);

                    }

                    @Override
                    public void onNativeAdExpired(@NonNull MaxAd maxAd) {
                        super.onNativeAdExpired(maxAd);
                    }
                }
        );
    }

    public void initApplovinSDK(Activity activity, String sdkKey) {
        AppLovinSdkInitializationConfiguration.Builder initConfigBuilder = AppLovinSdkInitializationConfiguration.builder(sdkKey);
        initConfigBuilder.setMediationProvider(AppLovinMediationProvider.MAX);

        AppLovinSdk.getInstance(activity).initialize(initConfigBuilder.build(), new AppLovinSdk.SdkInitializationListener() {
            @Override
            public void onSdkInitialized(AppLovinSdkConfiguration appLovinSdkConfiguration) {
                bannerView = new MaxAdView("1e6832d41bfbc09e");

                interstitialAd = new MaxInterstitialAd("3cca294797d09422");
                interstitialAd.setListener(interstitialAdListener);

                rewardedAd = MaxRewardedAd.getInstance("79618684af68f61f");
                rewardedAd.setListener(rewardedAdListener);

                initNativeAd();
            }
        });
    }
}
