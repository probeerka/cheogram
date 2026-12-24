package eu.siacs.conversations.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.common.base.Strings;
import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import eu.siacs.conversations.R;
import eu.siacs.conversations.entities.Conversation;
import eu.siacs.conversations.xmpp.manager.ScheduledMessageManager;
import eu.siacs.conversations.xmpp.manager.ScheduledMessageManager.ScheduledEntry;
import eu.siacs.conversations.xmpp.manager.ScheduledMessageManager.ScheduledException;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Dialog listing the messages this account has scheduled on the server (across all
 * conversations), with the ability to cancel each of them.
 */
public class ScheduledMessagesDialog {

    public static void show(final XmppActivity activity, final Conversation conversation) {
        final var connection = conversation.getAccount().getXmppConnection();
        if (connection == null || !conversation.getAccount().isOnlineAndConnected()) {
            // IQs are silently dropped on unbound streams, so don't even try
            Toast.makeText(activity, R.string.scheduled_offline, Toast.LENGTH_SHORT).show();
            return;
        }
        final var manager = connection.getManager(ScheduledMessageManager.class);

        final var content =
                LayoutInflater.from(activity)
                        .inflate(R.layout.dialog_scheduled_messages, null);
        final ProgressBar progress = content.findViewById(R.id.scheduled_progress);
        final TextView empty = content.findViewById(R.id.scheduled_empty);
        final ScrollView scroll = content.findViewById(R.id.scheduled_scroll);
        final LinearLayout container = content.findViewById(R.id.scheduled_container);

        final AlertDialog dialog =
                new MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.scheduled_messages)
                        .setView(content)
                        .setPositiveButton(R.string.ok, null)
                        .create();
        dialog.show();

        // List everything scheduled for the whole account; each row shows its recipient
        final var future = manager.queryScheduledMessages(null);
        Futures.addCallback(
                future,
                new FutureCallback<List<ScheduledEntry>>() {
                    @Override
                    public void onSuccess(final List<ScheduledEntry> entries) {
                        populate(activity, progress, empty, scroll, container, entries, manager);
                    }

                    @Override
                    public void onFailure(final Throwable throwable) {
                        progress.setVisibility(View.GONE);
                        empty.setText(stringResFor(throwable, R.string.scheduled_load_failed));
                        empty.setVisibility(View.VISIBLE);
                    }
                },
                ContextCompat.getMainExecutor(activity));
    }

    private static void populate(
            final Context context,
            final ProgressBar progress,
            final TextView empty,
            final ScrollView scroll,
            final LinearLayout container,
            final List<ScheduledEntry> entries,
            final ScheduledMessageManager manager) {
        progress.setVisibility(View.GONE);
        if (entries.isEmpty()) {
            empty.setVisibility(View.VISIBLE);
            return;
        }
        scroll.setVisibility(View.VISIBLE);
        container.removeAllViews();
        for (final var entry : entries) {
            final var row =
                    LayoutInflater.from(context)
                            .inflate(R.layout.item_scheduled_message, container, false);
            ((TextView) row.findViewById(R.id.scheduled_deliver_at))
                    .setText(formatDeliverAt(entry.deliverAtUnixSec));
            ((TextView) row.findViewById(R.id.scheduled_recipient))
                    .setText(entry.to == null ? "" : entry.to.toString());
            ((TextView) row.findViewById(R.id.scheduled_preview))
                    .setText(Strings.isNullOrEmpty(entry.preview) ? "…" : entry.preview);
            row.findViewById(R.id.scheduled_cancel)
                    .setOnClickListener(
                            v -> cancel(context, manager, entry, row, container, empty));
            container.addView(row);
        }
    }

    private static void cancel(
            final Context context,
            final ScheduledMessageManager manager,
            final ScheduledEntry entry,
            final View row,
            final LinearLayout container,
            final TextView empty) {
        final var future = manager.cancelScheduledMessage(entry.id);
        Futures.addCallback(
                future,
                new FutureCallback<Void>() {
                    @Override
                    public void onSuccess(final Void unused) {
                        container.removeView(row);
                        if (container.getChildCount() == 0) {
                            empty.setVisibility(View.VISIBLE);
                        }
                    }

                    @Override
                    public void onFailure(final Throwable throwable) {
                        toastError(context, throwable, R.string.scheduled_cancel_failed);
                    }
                },
                ContextCompat.getMainExecutor(context));
    }

    /** Formats a unix timestamp in the local time zone and locale. */
    private static String formatDeliverAt(final long deliverAtUnixSec) {
        final var date = new Date(deliverAtUnixSec * 1000L);
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault())
                .format(date);
    }

    public static void toastError(
            final Context context, final Throwable throwable, @StringRes final int fallback) {
        Toast.makeText(context, stringResFor(throwable, fallback), Toast.LENGTH_LONG).show();
    }

    @StringRes
    private static int stringResFor(final Throwable throwable, @StringRes final int fallback) {
        if (throwable instanceof ScheduledException scheduledException) {
            return switch (scheduledException.errorType) {
                case LIMIT_REACHED -> R.string.scheduled_limit_reached;
                case NOT_SUPPORTED -> R.string.scheduled_not_supported;
                case FORBIDDEN -> R.string.scheduled_forbidden;
                case BAD_REQUEST -> R.string.scheduled_bad_request;
                case MESSAGE_TOO_LARGE -> R.string.scheduled_too_large;
                case ENCRYPTION_FAILED -> R.string.scheduled_encryption_failed;
                default -> fallback;
            };
        }
        return fallback;
    }
}