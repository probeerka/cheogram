package eu.siacs.conversations.ui.util;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import com.google.android.material.color.MaterialColors;
import eu.siacs.conversations.R;
import eu.siacs.conversations.entities.Message;
import java.util.function.BooleanSupplier;

/**
 * Swipe-to-reply for messages of a {@link ListView}.
 *
 * <p>The message list of the conversation screen is a ListView (not a RecyclerView), so
 * ItemTouchHelper can not be used. This callback gets attached to the message bubbles by the
 * MessageAdapter and observes their touch stream without ever consuming an event: vertical
 * scrolling, clicks, the long press context menu and text selection inside the TextView keep
 * working through the normal view handling. Touches that start on the selectable message text
 * never even reach this callback because the TextView consumes them itself.
 *
 * <p>A left swipe moves the bubble (with resistance) up to a maximum of roughly 44dp. Crossing
 * the trigger threshold of roughly 26dp gives haptic feedback (KEYBOARD_TAP) and reveals a reply
 * icon next to the bubble. Releasing past the threshold triggers the reply.
 */
public class MessageReplySwipeCallback implements View.OnTouchListener {

    public interface ReplyTriggered {
        void onReplyTriggered(@NonNull Message message);
    }

    private static final float MAX_TRANSLATION_DP = 44f;
    private static final float TRIGGER_THRESHOLD_DP = 26f;
    private static final float RESISTANCE = 0.5f;
    private static final float ICON_SIZE_DP = 24f;
    private static final float ICON_MARGIN_DP = 8f;

    private final ListView listView;
    private final ArrayAdapter<Message> adapter;
    private final BooleanSupplier swipeEnabled;
    private final ReplyTriggered replyTriggered;

    private final float maxTranslation;
    private final float triggerThreshold;
    private final int touchSlop;
    private final int iconSize;
    private final int iconMargin;

    private float downX = 0;
    private float downY = 0;
    private boolean active = false;
    private boolean decided = false;
    private boolean horizontal = false;
    private boolean triggered = false;
    private Drawable replyIcon = null;
    private ViewGroup replyIconHost = null;

    public MessageReplySwipeCallback(
            final Context context,
            final ListView listView,
            final ArrayAdapter<Message> adapter,
            final BooleanSupplier swipeEnabled,
            final ReplyTriggered replyTriggered) {
        this.listView = listView;
        this.adapter = adapter;
        this.swipeEnabled = swipeEnabled;
        this.replyTriggered = replyTriggered;
        final var metrics = context.getResources().getDisplayMetrics();
        this.maxTranslation = MAX_TRANSLATION_DP * metrics.density;
        this.triggerThreshold = TRIGGER_THRESHOLD_DP * metrics.density;
        this.iconSize = Math.round(ICON_SIZE_DP * metrics.density);
        this.iconMargin = Math.round(ICON_MARGIN_DP * metrics.density);
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    @Override
    public boolean onTouch(final View view, final MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> begin(view, event);
            case MotionEvent.ACTION_MOVE -> move(view, event);
            case MotionEvent.ACTION_UP -> end(view, true);
            case MotionEvent.ACTION_CANCEL -> end(view, false);
            default -> {}
        }
        // never consume; scrolling, clicks, long presses and text selection keep
        // working through the regular view handling
        return false;
    }

    private void begin(final View view, final MotionEvent event) {
        reset(view);
        // raw coordinates are used because view relative coordinates shift while the
        // view is being translated
        this.downX = event.getRawX();
        this.downY = event.getRawY();
        this.active = isEligible(messageFor(view));
    }

    public float getDownRawX() {
        return downX;
    }

    public float getDownRawY() {
        return downY;
    }

    private void move(final View view, final MotionEvent event) {
        if (!active) {
            return;
        }
        final float dx = event.getRawX() - downX;
        final float dy = event.getRawY() - downY;
        if (!decided) {
            if (Math.abs(dx) < touchSlop && Math.abs(dy) < touchSlop) {
                return;
            }
            this.decided = true;
            // only a left swipe (and clearly more horizontal than vertical) replies
            this.horizontal = dx < 0 && Math.abs(dx) > Math.abs(dy);
            if (horizontal) {
                // don’t open the context menu mid-swipe
                view.cancelLongPress();
                // without this the ViewPager (chat <-> commands pages) intercepts
                // the horizontal drag after touchSlop and cancels the gesture on
                // the bubble, turning the reply swipe into a brief jitter
                view.getParent().requestDisallowInterceptTouchEvent(true);
            } else {
                this.active = false;
                return;
            }
        }
        if (!horizontal) {
            return;
        }
        // translate with resistance so the bubble never leaves the screen
        final float translation = Math.max(dx * RESISTANCE, -maxTranslation);
        view.setTranslationX(translation);
        final boolean pastThreshold = -translation >= triggerThreshold;
        if (pastThreshold != triggered) {
            this.triggered = pastThreshold;
            if (pastThreshold) {
                vibrateTap(view.getContext());
                showReplyIcon(view);
            } else {
                hideReplyIcon();
            }
        }
    }

    private void end(final View view, final boolean released) {
        final var message = active && horizontal ? messageFor(view) : null;
        final boolean fire = released && triggered && message != null;
        reset(view);
        if (fire) {
            replyTriggered.onReplyTriggered(message);
        }
    }

    private Message messageFor(final View view) {
        final int position = listView.getPositionForView(view);
        if (position == ListView.INVALID_POSITION || position >= adapter.getCount()) {
            return null;
        }
        return adapter.getItem(position);
    }

    private boolean isEligible(final Message message) {
        return message != null
                && !message.isDeleted()
                && message.getType() != Message.TYPE_STATUS
                && message.getType() != Message.TYPE_RTP_SESSION
                && swipeEnabled.getAsBoolean();
    }

    private void reset(final View view) {
        this.active = false;
        this.decided = false;
        this.horizontal = false;
        this.triggered = false;
        view.getParent().requestDisallowInterceptTouchEvent(false);
        if (view.getTranslationX() != 0) {
            view.animate().translationX(0).setDuration(150).start();
        }
        hideReplyIcon();
    }

    private void showReplyIcon(final View view) {
        final var parent = view.getParent();
        if (!(parent instanceof ViewGroup overlayHost)) {
            return;
        }
        final Drawable icon =
                ContextCompat.getDrawable(
                        overlayHost.getContext(), R.drawable.ic_reply_24dp);
        if (icon == null) {
            return;
        }
        icon.setTint(
                MaterialColors.getColor(
                        overlayHost, androidx.appcompat.R.attr.colorPrimary));
        final int left =
                Math.min(
                        view.getLeft() + view.getWidth() + iconMargin,
                        overlayHost.getWidth() - iconSize - iconMargin);
        final int top = view.getTop() + (view.getHeight() - iconSize) / 2;
        icon.setBounds(left, top, left + iconSize, top + iconSize);
        this.replyIcon = icon;
        this.replyIconHost = overlayHost;
        overlayHost.getOverlay().add(icon);
    }

    private void hideReplyIcon() {
        if (replyIcon == null) {
            return;
        }
        if (replyIconHost != null) {
            replyIconHost.getOverlay().remove(replyIcon);
        }
        this.replyIcon = null;
        this.replyIconHost = null;
    }

    private void vibrateTap(final Context context) {
        final Vibrator vibrator;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            final var manager =
                    (VibratorManager)
                            context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            vibrator = manager == null ? null : manager.getDefaultVibrator();
        } else {
            vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        }
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // EFFECT_CLICK is the predefined KEYBOARD_TAP effect
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK));
        } else {
            vibrator.vibrate(30);
        }
    }
}