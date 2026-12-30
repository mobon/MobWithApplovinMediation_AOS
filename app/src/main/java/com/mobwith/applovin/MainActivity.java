package com.enliple.mobon.admin;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.Filter;
import android.widget.Toast;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.applovin.mediation.MaxAd;
import com.applovin.mediation.MaxAdListener;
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
import com.applovin.sdk.AppLovinSdkInitializationConfiguration;
import com.applovin.sdk.AppLovinSdkUtils;
import com.enliple.mobon.admin.databinding.ActivityMainBinding;
import com.enliple.mobon.admin.databinding.ViewAdSectionBinding;
import com.mobwith.manager.LogPrint;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * applovin_mediation(MobWith 어댑터)를 포맷별로 확인하는 테스트 화면.
 *
 * <p>포맷마다 카드 하나가 대응되며, 카드에는 광고 단위 ID 입력란·현재 상태·로드/표시 버튼이 있다.
 * 입력한 광고 단위 ID 는 포맷별로 최근 {@link #MAX_UNIT_ID_HISTORY} 개까지 저장돼 드롭다운에서 다시 고를 수 있고,
 * 모든 콜백은 화면 아래 이벤트 로그에 시각과 함께 쌓이므로 logcat 없이도 흐름을 볼 수 있다.</p>
 */
public class MainActivity extends com.enliple.mobon.admin.BaseActivity<ActivityMainBinding> {

    private static final String SDK_KEY = "a8n9RgSlDrWTnHuspf5wUDRnwmKHeBtapwkKJkiTxkkRfEF9glHtSRCnEGOx_CMvGvCo05ZxeVV4zQRQdsp7uc";

    /** 처음 실행했을 때 입력란에 채워 둘 기본 광고 단위 ID. */
    private static final String DEFAULT_UNIT_BANNER = "1e6832d41bfbc09e";
    private static final String DEFAULT_UNIT_INTERSTITIAL = "3cca294797d09422";
    private static final String DEFAULT_UNIT_REWARDED = "79618684af68f61f";
    private static final String DEFAULT_UNIT_NATIVE = "102b2047e2ef11ed";

    /** 광고 단위 ID 입력 이력 저장소. 값은 최근 입력 순으로 줄바꿈 구분해 보관한다. */
    private static final String PREF_UNIT_ID_HISTORY = "unit_id_history";
    private static final String HISTORY_KEY_BANNER = "banner";
    private static final String HISTORY_KEY_INTERSTITIAL = "interstitial";
    private static final String HISTORY_KEY_REWARDED = "rewarded";
    private static final String HISTORY_KEY_NATIVE = "native";
    private static final String HISTORY_SEPARATOR = "\n";
    private static final int MAX_UNIT_ID_HISTORY = 5;

    /** {@link com.mobwith.applovinmediation.ApplovinMediationAdapter#getAdapterVersion()} 와 맞춘다. */
    private static final String ADAPTER_VERSION = "13.6.3.2";

    private static final int BANNER_HEIGHT_DP = 50;
    private static final int MAX_LOG_LINES = 300;

    /** 광고 포맷별 진행 상태. 카드의 배지에 그대로 표시된다. */
    private enum AdState {
        IDLE("대기", R.color.status_idle),
        LOADING("로딩 중", R.color.status_loading),
        READY("준비됨", R.color.status_ready),
        SHOWN("노출 중", R.color.status_shown),
        FAILED("실패", R.color.status_failed);

        private final String label;
        @ColorRes
        private final int colorRes;

        AdState(String label, @ColorRes int colorRes) {
            this.label = label;
            this.colorRes = colorRes;
        }
    }

    private final SimpleDateFormat logTimeFormat = new SimpleDateFormat("HH:mm:ss.SSS", Locale.KOREA);
    private final StringBuilder logBuffer = new StringBuilder();
    private int logLineCount;

    private SharedPreferences unitIdPrefs;

    private AdSection bannerSection;
    private AdSection interstitialSection;
    private AdSection rewardedSection;
    private AdSection nativeSection;

    private MaxAdView bannerView;
    private String bannerAdUnitId;
    private MaxInterstitialAd interstitialAd;
    private String interstitialAdUnitId;
    private MaxRewardedAd rewardedAd;
    private String rewardedAdUnitId;
    private MaxNativeAdLoader nativeAdLoader;
    private String nativeAdUnitId;
    private MaxAd loadedNativeAd;

    @Override
    protected int getLayoutResId() {
        return R.layout.activity_main;
    }

    @Override
    protected void initData() {
        unitIdPrefs = getSharedPreferences(PREF_UNIT_ID_HISTORY, Context.MODE_PRIVATE);
        binding.tvVersion.setText(getString(R.string.version_format, ADAPTER_VERSION, AppLovinSdk.VERSION));
    }

    @Override
    protected void initView() {
        bannerSection = new AdSection(binding.sectionBanner, getString(R.string.section_banner),
                HISTORY_KEY_BANNER, DEFAULT_UNIT_BANNER,
                getString(R.string.action_load), getString(R.string.action_remove));
        interstitialSection = new AdSection(binding.sectionInterstitial, getString(R.string.section_interstitial),
                HISTORY_KEY_INTERSTITIAL, DEFAULT_UNIT_INTERSTITIAL,
                getString(R.string.action_load), getString(R.string.action_show));
        rewardedSection = new AdSection(binding.sectionRewarded, getString(R.string.section_rewarded),
                HISTORY_KEY_REWARDED, DEFAULT_UNIT_REWARDED,
                getString(R.string.action_load), getString(R.string.action_show));
        nativeSection = new AdSection(binding.sectionNative, getString(R.string.section_native),
                HISTORY_KEY_NATIVE, DEFAULT_UNIT_NATIVE,
                getString(R.string.action_load), getString(R.string.action_remove));

        // 광고 단위 ID 를 고치면 기존 로드 결과는 더 이상 유효하지 않으므로 상태를 되돌린다.
        bannerSection.setOnUnitIdChanged(() -> bannerSection.setState(AdState.IDLE));
        nativeSection.setOnUnitIdChanged(() -> nativeSection.setState(AdState.IDLE));
        interstitialSection.setOnUnitIdChanged(() -> {
            interstitialSection.setState(AdState.IDLE);
            interstitialSection.setSecondaryEnabled(false);
        });
        rewardedSection.setOnUnitIdChanged(() -> {
            rewardedSection.setState(AdState.IDLE);
            rewardedSection.setSecondaryEnabled(false);
        });

        bannerSection.onPrimary(v -> {
            String unitId = bannerSection.commitUnitId();
            if (unitId == null) {
                return;
            }
            bannerSection.setState(AdState.LOADING);
            log(R.string.section_banner, "loadAd() 요청 · " + unitId);
            banner(unitId).loadAd();
        });
        bannerSection.onSecondary(v -> clearPreview());

        interstitialSection.onPrimary(v -> {
            String unitId = interstitialSection.commitUnitId();
            if (unitId == null) {
                return;
            }
            interstitialSection.setState(AdState.LOADING);
            log(R.string.section_interstitial, "loadAd() 요청 · " + unitId);
            interstitial(unitId).loadAd();
        });
        interstitialSection.onSecondary(v -> {
            if (interstitialAd == null) {
                return;
            }
            log(R.string.section_interstitial, "showAd() 요청 · " + interstitialAdUnitId);
            interstitialAd.showAd(MainActivity.this);
        });

        rewardedSection.onPrimary(v -> {
            String unitId = rewardedSection.commitUnitId();
            if (unitId == null) {
                return;
            }
            rewardedSection.setState(AdState.LOADING);
            log(R.string.section_rewarded, "loadAd() 요청 · " + unitId);
            rewarded(unitId).loadAd();
        });
        rewardedSection.onSecondary(v -> {
            if (rewardedAd == null) {
                return;
            }
            log(R.string.section_rewarded, "showAd() 요청 · " + rewardedAdUnitId);
            rewardedAd.showAd(MainActivity.this);
        });

        nativeSection.onPrimary(v -> {
            String unitId = nativeSection.commitUnitId();
            if (unitId == null) {
                return;
            }
            nativeSection.setState(AdState.LOADING);
            log(R.string.section_native, "loadAd() 요청 · " + unitId);
            nativeLoader(unitId).loadAd(createNativeAdView());
        });
        nativeSection.onSecondary(v -> clearPreview());

        binding.btnClearPreview.setOnClickListener(v -> clearPreview());
        binding.btnClearLog.setOnClickListener(v -> clearLog());
        binding.btnToggleLog.setOnClickListener(v -> toggleLog());

        setControlsEnabled(false);
        initApplovinSDK();
    }

    private void initApplovinSDK() {
        log(R.string.app_title, "AppLovin SDK 초기화 시작");

        AppLovinSdkInitializationConfiguration.Builder initConfigBuilder =
                AppLovinSdkInitializationConfiguration.builder(SDK_KEY);
        initConfigBuilder.setMediationProvider(AppLovinMediationProvider.MAX);

        AppLovinSdk.getInstance(this).initialize(initConfigBuilder.build(), configuration -> {
            setSdkStatus(getString(R.string.sdk_status_ready), R.color.status_ready);
            setControlsEnabled(true);
            log(R.string.app_title, "AppLovin SDK 초기화 완료 (" + configuration.getCountryCode() + ")");
        });
    }

    // ---------------------------------------------------------------- 광고 객체

    /*
     * 광고 객체는 생성할 때 광고 단위 ID 가 고정되므로, 입력한 ID 가 바뀌면 기존 객체를 해제하고 새로 만든다.
     */

    private MaxAdView banner(String unitId) {
        if (bannerView != null && unitId.equals(bannerAdUnitId)) {
            return bannerView;
        }
        if (bannerView != null) {
            removeFromPreview(bannerView);
            bannerView.setListener(null);
            bannerView.destroy();
        }

        bannerAdUnitId = unitId;
        bannerView = new MaxAdView(unitId);
        bannerView.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                AppLovinSdkUtils.dpToPx(this, BANNER_HEIGHT_DP)));
        // 테스트 중에는 자동 갱신이 로그를 흐리므로 수동 로드만 사용한다.
        bannerView.setExtraParameter("allow_pause_auto_refresh_immediately", "true");
        bannerView.stopAutoRefresh();
        bannerView.setListener(new MaxAdViewAdListener() {
            @Override
            public void onAdLoaded(@NonNull MaxAd maxAd) {
                bannerSection.setState(AdState.SHOWN);
                showInPreview(bannerView);
                log(R.string.section_banner, "onAdLoaded · " + maxAd.getNetworkName());
            }

            @Override
            public void onAdLoadFailed(@NonNull String adUnitId, @NonNull MaxError error) {
                bannerSection.setState(AdState.FAILED);
                log(R.string.section_banner, "onAdLoadFailed · " + error.getMessage());
            }

            @Override
            public void onAdDisplayFailed(@NonNull MaxAd maxAd, @NonNull MaxError error) {
                bannerSection.setState(AdState.FAILED);
                log(R.string.section_banner, "onAdDisplayFailed · " + error.getMessage());
            }

            @Override
            public void onAdClicked(@NonNull MaxAd maxAd) {
                log(R.string.section_banner, "onAdClicked");
            }

            @Override
            public void onAdDisplayed(@NonNull MaxAd maxAd) {
                log(R.string.section_banner, "onAdDisplayed");
            }

            @Override
            public void onAdHidden(@NonNull MaxAd maxAd) {
                log(R.string.section_banner, "onAdHidden");
            }

            @Override
            public void onAdExpanded(@NonNull MaxAd maxAd) {
                log(R.string.section_banner, "onAdExpanded");
            }

            @Override
            public void onAdCollapsed(@NonNull MaxAd maxAd) {
                log(R.string.section_banner, "onAdCollapsed");
            }
        });
        return bannerView;
    }

    private MaxInterstitialAd interstitial(String unitId) {
        if (interstitialAd != null && unitId.equals(interstitialAdUnitId)) {
            return interstitialAd;
        }
        if (interstitialAd != null) {
            interstitialAd.setListener(null);
            interstitialAd.destroy();
        }

        interstitialAdUnitId = unitId;
        interstitialAd = new MaxInterstitialAd(unitId);
        interstitialAd.setListener(new MaxAdListener() {
            @Override
            public void onAdLoaded(@NonNull MaxAd maxAd) {
                interstitialSection.setState(AdState.READY);
                interstitialSection.setSecondaryEnabled(true);
                log(R.string.section_interstitial, "onAdLoaded · " + maxAd.getNetworkName());
            }

            @Override
            public void onAdDisplayed(@NonNull MaxAd maxAd) {
                interstitialSection.setState(AdState.SHOWN);
                log(R.string.section_interstitial, "onAdDisplayed");
            }

            @Override
            public void onAdHidden(@NonNull MaxAd maxAd) {
                interstitialSection.setState(AdState.IDLE);
                interstitialSection.setSecondaryEnabled(false);
                log(R.string.section_interstitial, "onAdHidden");
            }

            @Override
            public void onAdClicked(@NonNull MaxAd maxAd) {
                log(R.string.section_interstitial, "onAdClicked");
            }

            @Override
            public void onAdLoadFailed(@NonNull String adUnitId, @NonNull MaxError error) {
                interstitialSection.setState(AdState.FAILED);
                interstitialSection.setSecondaryEnabled(false);
                log(R.string.section_interstitial, "onAdLoadFailed · " + error.getMessage());
            }

            @Override
            public void onAdDisplayFailed(@NonNull MaxAd maxAd, @NonNull MaxError error) {
                interstitialSection.setState(AdState.FAILED);
                interstitialSection.setSecondaryEnabled(false);
                log(R.string.section_interstitial, "onAdDisplayFailed · " + error.getMessage());
            }
        });
        return interstitialAd;
    }

    private MaxRewardedAd rewarded(String unitId) {
        if (rewardedAd != null && unitId.equals(rewardedAdUnitId)) {
            return rewardedAd;
        }
        if (rewardedAd != null) {
            rewardedAd.setListener(null);
            rewardedAd.destroy();
        }

        rewardedAdUnitId = unitId;
        rewardedAd = MaxRewardedAd.getInstance(unitId);
        rewardedAd.setListener(new MaxRewardedAdListener() {
            @Override
            public void onUserRewarded(@NonNull MaxAd maxAd, @NonNull MaxReward maxReward) {
                Toast.makeText(MainActivity.this,
                        getString(R.string.toast_reward, maxReward.getAmount(), maxReward.getLabel()),
                        Toast.LENGTH_SHORT).show();
                log(R.string.section_rewarded, "onUserRewarded · " + maxReward.getAmount() + " " + maxReward.getLabel());
            }

            @Override
            public void onAdLoaded(@NonNull MaxAd maxAd) {
                rewardedSection.setState(AdState.READY);
                rewardedSection.setSecondaryEnabled(true);
                log(R.string.section_rewarded, "onAdLoaded · " + maxAd.getNetworkName());
            }

            @Override
            public void onAdDisplayed(@NonNull MaxAd maxAd) {
                rewardedSection.setState(AdState.SHOWN);
                log(R.string.section_rewarded, "onAdDisplayed");
            }

            @Override
            public void onAdHidden(@NonNull MaxAd maxAd) {
                rewardedSection.setState(AdState.IDLE);
                rewardedSection.setSecondaryEnabled(false);
                log(R.string.section_rewarded, "onAdHidden");
            }

            @Override
            public void onAdClicked(@NonNull MaxAd maxAd) {
                log(R.string.section_rewarded, "onAdClicked");
            }

            @Override
            public void onAdLoadFailed(@NonNull String adUnitId, @NonNull MaxError error) {
                rewardedSection.setState(AdState.FAILED);
                rewardedSection.setSecondaryEnabled(false);
                log(R.string.section_rewarded, "onAdLoadFailed · " + error.getMessage());
            }

            @Override
            public void onAdDisplayFailed(@NonNull MaxAd maxAd, @NonNull MaxError error) {
                rewardedSection.setState(AdState.FAILED);
                rewardedSection.setSecondaryEnabled(false);
                log(R.string.section_rewarded, "onAdDisplayFailed · " + error.getMessage());
            }
        });
        return rewardedAd;
    }

    private MaxNativeAdLoader nativeLoader(String unitId) {
        if (nativeAdLoader != null && unitId.equals(nativeAdUnitId)) {
            return nativeAdLoader;
        }
        if (nativeAdLoader != null) {
            destroyLoadedNativeAd();
            nativeAdLoader.setNativeAdListener(null);
            nativeAdLoader.destroy();
        }

        nativeAdUnitId = unitId;
        nativeAdLoader = new MaxNativeAdLoader(unitId);
        nativeAdLoader.setNativeAdListener(new MaxNativeAdListener() {
            @Override
            public void onNativeAdLoaded(@Nullable MaxNativeAdView maxNativeAdView, @NonNull MaxAd maxAd) {
                // 이전 네이티브 광고는 반드시 해제해야 리소스가 누수되지 않는다.

                destroyLoadedNativeAd();
                loadedNativeAd = maxAd;

                nativeSection.setState(AdState.SHOWN);
                if (maxNativeAdView != null) {
                    showInPreview(maxNativeAdView);
                }
                log(R.string.section_native, "onNativeAdLoaded · " + maxAd.getNetworkName());
            }

            @Override
            public void onNativeAdLoadFailed(@NonNull String adUnitId, @NonNull MaxError error) {
                nativeSection.setState(AdState.FAILED);
                log(R.string.section_native, "onNativeAdLoadFailed · " + error.getMessage());
            }

            @Override
            public void onNativeAdClicked(@NonNull MaxAd maxAd) {
                log(R.string.section_native, "onNativeAdClicked");
            }

            @Override
            public void onNativeAdExpired(@NonNull MaxAd maxAd) {
                nativeSection.setState(AdState.IDLE);
                log(R.string.section_native, "onNativeAdExpired");
            }
        });
        return nativeAdLoader;
    }

    private MaxNativeAdView createNativeAdView() {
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
        return new MaxNativeAdView(binder, this);
    }

    private void destroyLoadedNativeAd() {
        if (nativeAdLoader != null && loadedNativeAd != null) {
            nativeAdLoader.destroy(loadedNativeAd);
        }
        loadedNativeAd = null;
    }

    // ---------------------------------------------------------------- 광고 단위 ID 이력

    /** 저장된 입력 이력을 최근 순으로 돌려준다. 이력이 없으면 기본 ID 하나만 담아 돌려준다. */
    private List<String> loadUnitIdHistory(String historyKey, String defaultUnitId) {
        List<String> history = new ArrayList<>();
        String stored = unitIdPrefs.getString(historyKey, null);

        if (!TextUtils.isEmpty(stored)) {
            for (String unitId : stored.split(HISTORY_SEPARATOR)) {
                if (!unitId.trim().isEmpty()) {
                    history.add(unitId.trim());
                }
            }
        }
        if (history.isEmpty()) {
            history.add(defaultUnitId);
        }
        return history;
    }

    /** 방금 사용한 ID 를 맨 앞으로 올리고 최근 {@link #MAX_UNIT_ID_HISTORY} 개만 남긴다. */
    private List<String> saveUnitIdHistory(String historyKey, String unitId, List<String> history) {
        List<String> updated = new ArrayList<>(history);
        updated.remove(unitId);
        updated.add(0, unitId);
        if (updated.size() > MAX_UNIT_ID_HISTORY) {
            updated = new ArrayList<>(updated.subList(0, MAX_UNIT_ID_HISTORY));
        }

        unitIdPrefs.edit()
                .putString(historyKey, TextUtils.join(HISTORY_SEPARATOR, updated))
                .apply();
        return updated;
    }

    /**
     * 입력 중인 글자로 목록이 걸러지면 저장된 ID 를 다시 고르기 어렵다.
     * 필터를 비워 드롭다운이 항상 저장된 전체 목록을 보여주게 한다.
     */
    private ArrayAdapter<String> createUnitIdAdapter(List<String> history) {
        return new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, new ArrayList<>(history)) {
            private final Filter passThroughFilter = new Filter() {
                @Override
                protected FilterResults performFiltering(CharSequence constraint) {
                    return new FilterResults();
                }

                @Override
                protected void publishResults(CharSequence constraint, FilterResults results) {
                    // 걸러내지 않으므로 갱신할 것이 없다.
                }
            };

            @NonNull
            @Override
            public Filter getFilter() {
                return passThroughFilter;
            }
        };
    }

    // ---------------------------------------------------------------- 미리보기

    private void showInPreview(@NonNull View adView) {
        binding.adContainer.removeAllViews();
        if (adView.getParent() instanceof ViewGroup) {
            ((ViewGroup) adView.getParent()).removeView(adView);
        }
        binding.adContainer.addView(adView);
        binding.tvPreviewEmpty.setVisibility(View.GONE);
    }

    private void removeFromPreview(@NonNull View adView) {
        if (adView.getParent() == binding.adContainer) {
            binding.adContainer.removeView(adView);
            binding.tvPreviewEmpty.setVisibility(View.VISIBLE);
        }
    }

    private void clearPreview() {
        binding.adContainer.removeAllViews();
        binding.tvPreviewEmpty.setVisibility(View.VISIBLE);

        if (bannerSection != null) {
            bannerSection.setState(AdState.IDLE);
        }
        if (nativeSection != null) {
            nativeSection.setState(AdState.IDLE);
        }
    }

    // ---------------------------------------------------------------- 상태 / 로그

    private void setSdkStatus(String label, @ColorRes int colorRes) {
        binding.tvSdkStatus.setText(label);
        binding.tvSdkStatus.setBackgroundTintList(
                ColorStateList.valueOf(ContextCompat.getColor(this, colorRes)));
    }

    /** SDK 초기화 전에는 모든 버튼을, 초기화 후에는 아직 준비되지 않은 "표시" 버튼만 막는다. */
    private void setControlsEnabled(boolean enabled) {
        bannerSection.setPrimaryEnabled(enabled);
        bannerSection.setSecondaryEnabled(enabled);
        nativeSection.setPrimaryEnabled(enabled);
        nativeSection.setSecondaryEnabled(enabled);

        interstitialSection.setPrimaryEnabled(enabled);
        rewardedSection.setPrimaryEnabled(enabled);
        interstitialSection.setSecondaryEnabled(false);
        rewardedSection.setSecondaryEnabled(false);
    }

    private void log(int tagRes, String message) {
        String line = "[" + logTimeFormat.format(new Date()) + "] " + getString(tagRes) + " · " + message;
        LogPrint.d(line);

        runOnUiThread(() -> {
            if (logLineCount == 0) {
                binding.tvLog.setText(null);
            }
            logBuffer.append(line).append('\n');
            logLineCount++;

            while (logLineCount > MAX_LOG_LINES) {
                int lineEnd = logBuffer.indexOf("\n");
                if (lineEnd < 0) {
                    break;
                }
                logBuffer.delete(0, lineEnd + 1);
                logLineCount--;
            }

            binding.tvLog.setText(logBuffer.toString());
            binding.scrollLog.post(() -> binding.scrollLog.fullScroll(View.FOCUS_DOWN));
        });
    }

    private void clearLog() {
        logBuffer.setLength(0);
        logLineCount = 0;
        binding.tvLog.setText(R.string.log_empty);
    }

    private void toggleLog() {
        boolean collapsed = binding.scrollLog.getVisibility() == View.GONE;
        binding.scrollLog.setVisibility(collapsed ? View.VISIBLE : View.GONE);
        binding.btnToggleLog.setText(collapsed ? R.string.action_collapse : R.string.action_expand);
    }

    @Override
    protected void onDestroy() {
        if (bannerView != null) {
            bannerView.setListener(null);
            bannerView.destroy();
        }
        if (interstitialAd != null) {
            interstitialAd.setListener(null);
            interstitialAd.destroy();
        }
        if (rewardedAd != null) {
            rewardedAd.setListener(null);
            rewardedAd.destroy();
        }
        if (nativeAdLoader != null) {
            destroyLoadedNativeAd();
            nativeAdLoader.setNativeAdListener(null);
            nativeAdLoader.destroy();
        }
        super.onDestroy();
    }

    /** view_ad_section.xml 한 장을 감싸 광고 단위 ID 입력·상태 표시·버튼 제어를 담당한다. */
    private final class AdSection {

        private final ViewAdSectionBinding view;
        private final String historyKey;

        private List<String> history;
        private Runnable onUnitIdChanged;

        AdSection(ViewAdSectionBinding view, String title, String historyKey, String defaultUnitId,
                  String primaryLabel, String secondaryLabel) {
            this.view = view;
            this.historyKey = historyKey;
            this.history = loadUnitIdHistory(historyKey, defaultUnitId);

            view.tvTitle.setText(title);
            view.btnPrimary.setText(primaryLabel);
            view.btnSecondary.setText(secondaryLabel);
            view.inputUnitId.setHint(getString(R.string.hint_unit_id_format, title));

            // 가장 마지막에 사용한 ID 를 미리 채워 두고, 나머지는 드롭다운에서 고른다.
            view.etUnitId.setText(history.get(0));
            applyHistoryToDropdown();

            view.etUnitId.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) { }

                @Override
                public void afterTextChanged(Editable s) {
                    view.inputUnitId.setError(null);
                    if (onUnitIdChanged != null) {
                        onUnitIdChanged.run();
                    }
                }
            });

            setState(AdState.IDLE);
        }

        void onPrimary(View.OnClickListener listener) {
            view.btnPrimary.setOnClickListener(listener);
        }

        void onSecondary(View.OnClickListener listener) {
            view.btnSecondary.setOnClickListener(listener);
        }

        void setOnUnitIdChanged(Runnable listener) {
            this.onUnitIdChanged = listener;
        }

        /**
         * 입력된 광고 단위 ID 를 확인해 이력에 저장하고 돌려준다.
         * 비어 있으면 입력란에 오류를 표시하고 {@code null} 을 돌려준다.
         */
        @Nullable
        String commitUnitId() {
            String unitId = view.etUnitId.getText().toString().trim();
            if (unitId.isEmpty()) {
                view.inputUnitId.setError(getString(R.string.error_unit_id_empty));
                return null;
            }

            view.inputUnitId.setError(null);
            view.etUnitId.clearFocus();
            view.etUnitId.dismissDropDown();

            history = saveUnitIdHistory(historyKey, unitId, history);
            applyHistoryToDropdown();
            return unitId;
        }

        private void applyHistoryToDropdown() {
            view.etUnitId.setAdapter(createUnitIdAdapter(history));
        }

        void setPrimaryEnabled(boolean enabled) {
            view.btnPrimary.setEnabled(enabled);
        }

        void setSecondaryEnabled(boolean enabled) {
            view.btnSecondary.setEnabled(enabled);
        }

        void setState(AdState state) {
            view.tvStatus.setText(state.label);
            view.tvStatus.setBackgroundTintList(
                    ColorStateList.valueOf(ContextCompat.getColor(MainActivity.this, state.colorRes)));
            view.progress.setVisibility(state == AdState.LOADING ? View.VISIBLE : View.GONE);
        }
    }
}
