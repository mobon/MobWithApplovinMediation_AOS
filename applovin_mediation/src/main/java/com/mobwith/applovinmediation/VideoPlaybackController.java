package com.mobwith.applovinmediation;

import android.app.Activity;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewTreeObserver;

import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;

import com.mobwith.adapters.VideoAdapter;

/**
 * 동영상 네이티브 광고의 재생을 화면 상태에 맞춰 제어한다.
 * <ul>
 *     <li>스크롤로 광고가 절반 넘게 가려지면 멈추고, 다시 절반 이상 드러나면 이어서 재생한다.</li>
 *     <li>앱이 백그라운드로 내려가거나 다른 앱·창이 위로 올라오면 멈추고, 돌아오면 이어서 재생한다.</li>
 * </ul>
 */
final class VideoPlaybackController implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnScrollChangedListener, ViewTreeObserver.OnGlobalLayoutListener,
        ViewTreeObserver.OnWindowFocusChangeListener, DefaultLifecycleObserver {

    /** 노출 면적이 이 비율 미만이면 가려진 것으로 본다. */
    private static final float VISIBLE_AREA_THRESHOLD = 0.5f;

    private final View videoView;
    private final VideoAdapter videoAdapter;
    private final Rect visibleRect = new Rect();

    /** 리스너를 떼어낼 때 붙일 당시의 옵저버가 필요하다. 뷰가 떨어지면 다른 인스턴스가 돌아올 수 있다. */
    private ViewTreeObserver viewTreeObserver;

    private Lifecycle lifecycle;

    /** 액티비티가 화면 앞에 있는지. 생명주기를 알 수 없는 액티비티면 창 포커스만으로 판단한다. */
    private boolean foreground = true;

    /** 이 컨트롤러가 멈춘 재생만 다시 돌린다. 광고가 끝났거나 다른 이유로 멈춘 재생은 건드리지 않는다. */
    private boolean pausedByController;

    /** 뷰가 떨어지면 플레이어도 정리되므로 그 뒤의 콜백은 모두 무시한다. */
    private boolean released;

    /** 메인 스레드에서 호출해야 한다. */
    static void attach(View videoView, VideoAdapter videoAdapter, Activity activity) {
        VideoPlaybackController controller = new VideoPlaybackController(videoView, videoAdapter);

        if (activity instanceof LifecycleOwner) {
            Lifecycle activityLifecycle = ((LifecycleOwner) activity).getLifecycle();
            controller.lifecycle = activityLifecycle;
            controller.foreground = activityLifecycle.getCurrentState().isAtLeast(Lifecycle.State.RESUMED);
            activityLifecycle.addObserver(controller);
        }

        videoView.addOnAttachStateChangeListener(controller);
        if (videoView.isAttachedToWindow()) {
            controller.onViewAttachedToWindow(videoView);
        }
    }

    private VideoPlaybackController(View videoView, VideoAdapter videoAdapter) {
        this.videoView = videoView;
        this.videoAdapter = videoAdapter;
    }

    // region 뷰 쪽 신호

    @Override
    public void onViewAttachedToWindow(View v) {
        if (released) {
            return;
        }

        ViewTreeObserver observer = videoView.getViewTreeObserver();
        if (observer.isAlive()) {
            observer.addOnScrollChangedListener(this);
            observer.addOnGlobalLayoutListener(this);
            observer.addOnWindowFocusChangeListener(this);
            viewTreeObserver = observer;
        }

        // 붙는 시점에 이미 화면 밖이거나 창이 가려져 있을 수 있다.
        updatePlayback();
    }

    @Override
    public void onViewDetachedFromWindow(View v) {
        release();
    }

    @Override
    public void onScrollChanged() {
        updatePlayback();
    }

    @Override
    public void onGlobalLayout() {
        updatePlayback();
    }

    /** 홈으로 나가거나 다른 앱·대화상자가 위로 올라오면 창 포커스를 잃는다. */
    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        updatePlayback();
    }

    // endregion

    // region 액티비티 생명주기 신호

    @Override
    public void onResume(@NonNull LifecycleOwner owner) {
        foreground = true;
        updatePlayback();
    }

    @Override
    public void onPause(@NonNull LifecycleOwner owner) {
        foreground = false;
        updatePlayback();
    }

    @Override
    public void onDestroy(@NonNull LifecycleOwner owner) {
        release();
    }

    // endregion

    private void updatePlayback() {
        if (released) {
            return;
        }

        if (shouldPlay()) {
            if (pausedByController) {
                pausedByController = false;
                videoAdapter.resumeVideo();
            }
        } else if (!videoAdapter.isPaused()) {
            videoAdapter.pauseVideo();
            // 아직 재생 전이라 멈출 것이 없었으면 다시 재생할 책임도 지지 않는다.
            pausedByController = videoAdapter.isPaused();
        }
    }

    private boolean shouldPlay() {
        return foreground && videoView.hasWindowFocus() && isMostlyVisible();
    }

    /** 부모에 잘린 뒤 실제로 보이는 면적이 전체의 절반 이상인지. */
    private boolean isMostlyVisible() {
        if (!videoView.isShown() || videoView.getWindowVisibility() != View.VISIBLE) {
            return false;
        }

        int width = videoView.getWidth();
        int height = videoView.getHeight();
        if (width <= 0 || height <= 0) {
            return false;
        }

        if (!videoView.getGlobalVisibleRect(visibleRect)) {
            return false;
        }

        long visibleArea = (long) visibleRect.width() * visibleRect.height();
        return visibleArea >= (long) ((long) width * height * VISIBLE_AREA_THRESHOLD);
    }

    private void release() {
        released = true;
        videoView.removeOnAttachStateChangeListener(this);

        if (viewTreeObserver != null && viewTreeObserver.isAlive()) {
            viewTreeObserver.removeOnScrollChangedListener(this);
            viewTreeObserver.removeOnGlobalLayoutListener(this);
            viewTreeObserver.removeOnWindowFocusChangeListener(this);
        }
        viewTreeObserver = null;

        if (lifecycle != null) {
            lifecycle.removeObserver(this);
            lifecycle = null;
        }
    }
}
