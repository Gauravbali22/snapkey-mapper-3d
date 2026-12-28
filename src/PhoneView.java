package io.github.damienllado.snapkeymapper;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.ImageDecoder;
import android.graphics.PorterDuff;
import android.graphics.drawable.Animatable2;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import java.io.IOException;
import java.lang.ref.WeakReference;

/** The 3D friend of the app and his giant phone: asleep, listening, worried, and jumping when the key is pressed. */
final class PhoneView extends ImageView {
    static final int SLEEPING = 0, HAPPY = 1, WORRIED = 2;
    static final String TAG = "phone";
    private static final String[] CLIPS = {"sleep", "idle", "worry"};

    private static WeakReference<PhoneView> shown = new WeakReference<PhoneView>(null);

    private int mood = -1;
    private int playing = -1;
    private boolean loading, wanted;
    private boolean jumping;
    private boolean attached;
    private int request;
    /** Decoded ahead, so that the jump starts with the press and not after it. */
    private Drawable press;

    PhoneView(Context context) {
        super(context);
        setTag(TAG);
        setScaleType(ScaleType.FIT_CENTER);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (Ui.night) setColorFilter(0xFFC3CBF2, PorterDuff.Mode.MULTIPLY);
        setOnClickListener(new OnClickListener() {
            @Override public void onClick(View view) {
                jump();
            }
        });
    }

    /** The real key was pressed: he presses his and jumps. */
    static void poke() {
        Fast.MAIN.post(new Runnable() {
            @Override public void run() {
                PhoneView view = shown.get();
                if (view != null) view.jump();
            }
        });
    }

    void setListening(boolean listening) {
        setMood(listening ? HAPPY : SLEEPING);
    }

    void setMood(int value) {
        if (value == mood) return;
        mood = value;
        // The page may set it twice in a row: only the last one counts.
        Fast.MAIN.post(new Runnable() {
            @Override public void run() {
                if (!jumping && mood != playing) rest();
            }
        });
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        shown = new WeakReference<PhoneView>(this);
        if (mood >= 0) rest();
        prepare();
    }

    /** A page that comes back in front takes the key presses back too. */
    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible) shown = new WeakReference<PhoneView>(this);
    }

    @Override protected void onDetachedFromWindow() {
        attached = false;
        jumping = false;
        request++;
        if (getDrawable() instanceof AnimatedImageDrawable) ((AnimatedImageDrawable) getDrawable()).stop();
        super.onDetachedFromWindow();
    }

    private interface Ready {
        void ready(Drawable drawable);
    }

    private void load(final String name, final Ready then) {
        final AssetManager assets = getContext().getAssets();
        Fast.worker().post(new Runnable() {
            @Override public void run() {
                try {
                    final Drawable drawable = ImageDecoder.decodeDrawable(
                            ImageDecoder.createSource(assets, "scene/" + name + ".webp"));
                    Fast.MAIN.post(new Runnable() {
                        @Override public void run() {
                            then.ready(drawable);
                        }
                    });
                } catch (IOException ignored) {
                } catch (RuntimeException ignored) {
                }
            }
        });
    }

    /** The loop of the current mood. The previous image stays until the next one is ready. */
    private void rest() {
        final int mine = ++request;
        playing = mood;
        load(CLIPS[mood], new Ready() {
            @Override public void ready(Drawable drawable) {
                if (mine != request || jumping) return;
                setImageDrawable(drawable);
                start(drawable, true);
            }
        });
    }

    private void prepare() {
        if (press != null || loading) return;
        loading = true;
        load("press", new Ready() {
            @Override public void ready(Drawable drawable) {
                loading = false;
                press = drawable;
                if (wanted) {
                    wanted = false;
                    jump();
                }
            }
        });
    }

    private void start(Drawable drawable, boolean loop) {
        if (!(drawable instanceof AnimatedImageDrawable) || !attached || !ValueAnimator.areAnimatorsEnabled()) return;
        AnimatedImageDrawable clip = (AnimatedImageDrawable) drawable;
        clip.setRepeatCount(loop ? AnimatedImageDrawable.REPEAT_INFINITE : 0);
        clip.start();
    }

    private void jump() {
        if (jumping || !attached || !isShown() || !ValueAnimator.areAnimatorsEnabled()) return;
        if (!(press instanceof AnimatedImageDrawable)) {
            wanted = true;
            prepare();
            return;
        }
        final AnimatedImageDrawable clip = (AnimatedImageDrawable) press;
        press = null;
        jumping = true;
        request++;
        clip.registerAnimationCallback(new Animatable2.AnimationCallback() {
            @Override public void onAnimationEnd(Drawable drawable) {
                if (!jumping) return;
                jumping = false;
                if (mood >= 0) rest();
                prepare();
            }
        });
        setImageDrawable(clip);
        start(clip, false);
    }
}
