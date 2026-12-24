package eu.siacs.conversations.ui;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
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
import eu.siacs.conversations.entities.Message;
import eu.siacs.conversations.xmpp.Jid;
import eu.siacs.conversations.xmpp.manager.ScheduledMessageManager;
import eu.siacs.conversations.xmpp.manager.ScheduledMessageManager.ScheduledEntry;
import eu.siacs.conversations.xmpp.manager.ScheduledMessageManager.ScheduledException;
import java.text.DateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Dialog listing the messages this account has scheduled on the server but that have not been
 * delivered yet (the server drops an entry as soon as its timer fires). Messages can be edited
 * or cancelled from here. Editing is implemented as cancel + re-schedule because the protocol
 * has no update operation; the full plaintext needed for that is cached locally at scheduling
 * time (server previews are truncated).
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

        refreshList(activity, conversation, progress, empty, scroll, container, manager);
    }

    private static void refreshList(
            final XmppActivity activity,
            final Conversation conversation,
            final ProgressBar progress,
            final TextView empty,
            final ScrollView scroll,
            final LinearLayout container,
            final ScheduledMessageManager manager) {
        progress.setVisibility(View.VISIBLE);
        empty.setVisibility(View.GONE);
        scroll.setVisibility(View.GONE);
        // List everything scheduled for the whole account; each row shows its recipient
        final var future = manager.queryScheduledMessages(null);
        Futures.addCallback(
                future,
                new FutureCallback<List<ScheduledEntry>>() {
                    @Override
                    public void onSuccess(final List<ScheduledEntry> entries) {
                        populate(
                                activity,
                                conversation,
                                progress,
                                empty,
                                scroll,
                                container,
                                entries,
                                manager);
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
            final XmppActivity activity,
            final Conversation conversation,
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
                    LayoutInflater.from(activity)
                            .inflate(R.layout.item_scheduled_message, container, false);
            ((TextView) row.findViewById(R.id.scheduled_deliver_at))
                    .setText(formatDeliverAt(entry.deliverAtUnixSec));
            ((TextView) row.findViewById(R.id.scheduled_recipient))
                    .setText(entry.to == null ? "" : entry.to.toString());
            ((TextView) row.findViewById(R.id.scheduled_preview))
                    .setText(Strings.isNullOrEmpty(entry.preview) ? "…" : entry.preview);
            row.findViewById(R.id.scheduled_edit)
                    .setOnClickListener(
                            v ->
                                    edit(
                                            activity,
                                            conversation,
                                            manager,
                                            entry,
                                            container,
                                            empty,
                                            progress,
                                            scroll));
            row.findViewById(R.id.scheduled_cancel)
                    .setOnClickListener(v -> cancel(activity, manager, entry, row, container, empty));
            container.addView(row);
        }
    }

    private static void cancel(
            final XmppActivity activity,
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
                        toastError(activity, throwable, R.string.scheduled_cancel_failed);
                    }
                },
                ContextCompat.getMainExecutor(activity));
    }

    private static void edit(
            final XmppActivity activity,
            final Conversation conversation,
            final ScheduledMessageManager manager,
            final ScheduledEntry entry,
            final LinearLayout container,
            final TextView empty,
            final ProgressBar progress,
            final ScrollView scroll) {
        final var content =
                LayoutInflater.from(activity)
                        .inflate(R.layout.dialog_edit_scheduled_message, null);
        final EditText textInput = content.findViewById(R.id.scheduled_edit_text);
        final TextView timeView = content.findViewById(R.id.scheduled_edit_time);

        final var cachedText = manager.cachedText(entry.id);
        textInput.setText(cachedText != null ? cachedText : Strings.nullToEmpty(entry.preview));
        textInput.setSelection(textInput.getText().length());

        final long[] deliverAt = {entry.deliverAtUnixSec};
        timeView.setText(formatDeliverAt(deliverAt[0]));
        timeView.setOnClickListener(v -> pickTime(activity, deliverAt, timeView));

        final AlertDialog dialog =
                new MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.scheduled_edit_title)
                        .setView(content)
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.save, null)
                        .create();
        dialog.setOnShowListener(
                d ->
                        dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                                .setOnClickListener(
                                        v -> {
                                            final String text =
                                                    textInput.getText().toString().trim();
                                            if (text.isEmpty()) {
                                                Toast.makeText(
                                                                activity,
                                                                R.string.scheduled_empty_text,
                                                                Toast.LENGTH_SHORT)
                                                        .show();
                                                return;
                                            }
                                            final long nowSec =
                                                    System.currentTimeMillis() / 1000;
                                            if (deliverAt[0] <= nowSec) {
                                                Toast.makeText(
                                                                activity,
                                                                R.string.scheduled_must_be_future,
                                                                Toast.LENGTH_SHORT)
                                                        .show();
                                                return;
                                            }
                                            if (deliverAt[0] > nowSec + 365L * 24 * 3600) {
                                                Toast.makeText(
                                                                activity,
                                                                R.string.scheduled_too_far_future,
                                                                Toast.LENGTH_SHORT)
                                                        .show();
                                                return;
                                            }
                                            final var connection =
                                                    conversation.getAccount().getXmppConnection();
                                            if (connection == null
                                                    || !conversation.getAccount()
                                                            .isOnlineAndConnected()) {
                                                Toast.makeText(
                                                                activity,
                                                                R.string.scheduled_offline,
                                                                Toast.LENGTH_SHORT)
                                                        .show();
                                                return;
                                            }
                                            final Conversation target =
                                                    findConversation(activity, entry.to);
                                            if (target == null) {
                                                Toast.makeText(
                                                                activity,
                                                                R.string.scheduled_conversation_not_found,
                                                                Toast.LENGTH_LONG)
                                                        .show();
                                                return;
                                            }
                                            dialog.dismiss();
                                            reschedule(
                                                    activity,
                                                    manager,
                                                    target,
                                                    entry,
                                                    text,
                                                    deliverAt[0],
                                                    container,
                                                    empty,
                                                    progress,
                                                    scroll);
                                        }));
        dialog.show();
    }

    /** Cancel + re-schedule, because the protocol offers no update operation. */
    private static void reschedule(
            final XmppActivity activity,
            final ScheduledMessageManager manager,
            final Conversation conversation,
            final ScheduledEntry entry,
            final String text,
            final long deliverAtUnixSec,
            final LinearLayout container,
            final TextView empty,
            final ProgressBar progress,
            final ScrollView scroll) {
        final int encryption = manager.cachedEncryption(entry.id);
        final Message message =
                new Message(
                        conversation,
                        text,
                        encryption >= 0 ? encryption : conversation.getNextEncryption());
        message.setThread(conversation.getThread());
        final var deleteFuture = manager.deleteScheduledMessage(entry.id);
        Futures.addCallback(
                deleteFuture,
                new FutureCallback<Boolean>() {
                    @Override
                    public void onSuccess(final Boolean deleted) {
                        if (!deleted) {
                            Toast.makeText(
                                            activity,
                                            R.string.scheduled_already_delivered,
                                            Toast.LENGTH_LONG)
                                    .show();
                            refreshList(
                                    activity,
                                    conversation,
                                    progress,
                                    empty,
                                    scroll,
                                    container,
                                    manager);
                            return;
                        }
                        final var scheduleFuture =
                                manager.scheduleMessage(message, deliverAtUnixSec);
                        Futures.addCallback(
                                scheduleFuture,
                                new FutureCallback<String>() {
                                    @Override
                                    public void onSuccess(final String serverId) {
                                        Toast.makeText(
                                                        activity,
                                                        R.string.scheduled_success,
                                                        Toast.LENGTH_SHORT)
                                                .show();
                                        refreshList(
                                                activity,
                                                conversation,
                                                progress,
                                                empty,
                                                scroll,
                                                container,
                                                manager);
                                    }

                                    @Override
                                    public void onFailure(final Throwable throwable) {
                                        Toast.makeText(
                                                        activity,
                                                        R.string.scheduled_reschedule_failed,
                                                        Toast.LENGTH_LONG)
                                                .show();
                                        refreshList(
                                                activity,
                                                conversation,
                                                progress,
                                                empty,
                                                scroll,
                                                container,
                                                manager);
                                    }
                                },
                                ContextCompat.getMainExecutor(activity));
                    }

                    @Override
                    public void onFailure(final Throwable throwable) {
                        toastError(activity, throwable, R.string.scheduled_cancel_failed);
                    }
                },
                ContextCompat.getMainExecutor(activity));
    }

    private static void pickTime(
            final XmppActivity activity, final long[] deliverAt, final TextView timeView) {
        final Calendar current = Calendar.getInstance();
        current.setTimeInMillis(deliverAt[0] * 1000L);
        final Calendar today = Calendar.getInstance();
        final DatePickerDialog datePickerDialog =
                new DatePickerDialog(
                        activity,
                        (view, year, month, dayOfMonth) -> {
                            final TimePickerDialog timePickerDialog =
                                    new TimePickerDialog(
                                            activity,
                                            (timeView2, hourOfDay, minute) -> {
                                                final Calendar when = Calendar.getInstance();
                                                when.set(year, month, dayOfMonth, hourOfDay, minute, 0);
                                                when.set(Calendar.MILLISECOND, 0);
                                                deliverAt[0] = when.getTimeInMillis() / 1000;
                                                timeView.setText(formatDeliverAt(deliverAt[0]));
                                            },
                                            current.get(Calendar.HOUR_OF_DAY),
                                            current.get(Calendar.MINUTE),
                                            android.text.format.DateFormat.is24HourFormat(activity));
                            timePickerDialog.setTitle(R.string.scheduled_pick_time);
                            timePickerDialog.show();
                        },
                        current.get(Calendar.YEAR),
                        current.get(Calendar.MONTH),
                        current.get(Calendar.DAY_OF_MONTH));
        datePickerDialog.setTitle(R.string.scheduled_pick_date);
        datePickerDialog.getDatePicker().setMinDate(today.getTimeInMillis());
        datePickerDialog.show();
    }

    private static Conversation findConversation(final XmppActivity activity, final Jid to) {
        if (to == null) {
            return null;
        }
        for (final var candidate : activity.xmppConnectionService.getConversations()) {
            if (candidate.getAddress() != null
                    && candidate.getAddress().asBareJid().equals(to.asBareJid())) {
                return candidate;
            }
        }
        return null;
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