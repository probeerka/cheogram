/*
 * Copyright (c) 2018, Daniel Gultsch All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without modification,
 * are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 * list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 * this list of conditions and the following disclaimer in the documentation and/or
 * other materials provided with the distribution.
 *
 * 3. Neither the name of the copyright holder nor the names of its contributors
 * may be used to endorse or promote products derived from this software without
 * specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON
 * ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

package eu.siacs.conversations.ui.util;

import android.content.ActivityNotFoundException;
import android.content.ClipboardManager;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.SpannableStringBuilder;
import android.text.style.URLSpan;
import android.widget.Toast;

import java.util.regex.Matcher;

import android.os.Build;
import android.widget.Toast;
import androidx.annotation.StringRes;
import com.google.common.collect.Iterables;
import de.gultsch.common.Linkify;
import eu.siacs.conversations.R;
import eu.siacs.conversations.entities.DownloadableFile;
import eu.siacs.conversations.entities.Message;
import eu.siacs.conversations.persistance.FileBackend;
import eu.siacs.conversations.ui.ConversationsActivity;
import eu.siacs.conversations.ui.XmppActivity;
import eu.siacs.conversations.utils.XmppUri;
import eu.siacs.conversations.xmpp.Jid;
import java.util.Arrays;
import java.util.Collection;

public class ShareUtil {

    private static final Collection<String> SCHEMES_COPY_PATH_ONLY =
            Arrays.asList("xmpp", "mailto", "tel");


    public static void share(XmppActivity activity, Message message) {
        Intent shareIntent = new Intent();
        shareIntent.setAction(Intent.ACTION_SEND);
        if (message.isGeoUri()) {
            shareIntent.putExtra(Intent.EXTRA_TEXT, message.getRawBody());
            shareIntent.setType("text/plain");
        } else if (!message.isFileOrImage()) {
            shareIntent.putExtra(Intent.EXTRA_TEXT, message.getQuoteableBody());
            shareIntent.setType("text/plain");
            shareIntent.putExtra(
                    ConversationsActivity.EXTRA_AS_QUOTE,
                    message.getStatus() == Message.STATUS_RECEIVED);
        } else {
            final DownloadableFile file =
                    activity.xmppConnectionService.getFileBackend().getFile(message);
            final var fp = message.getFileParams();
            final var name = fp == null ? null : fp.getName();
            final var displayName = name == null ? file.getName() : name;
            final var uri =
                    FileBackend.getUriForFile(activity, file, displayName)
                            .buildUpon()
                            .appendQueryParameter("uuid", message.getUuid())
                            .build();
            try {
                shareIntent.putExtra(Intent.EXTRA_STREAM, uri);
            } catch (SecurityException e) {
                Toast.makeText(
                                activity,
                                activity.getString(
                                        R.string.no_permission_to_access_x, file.getAbsolutePath()),
                                Toast.LENGTH_SHORT)
                        .show();
                return;
            }
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            String mime = message.getMimeType();
            if (mime == null) {
                mime = "*/*";
            }
            shareIntent.setType(mime);
        }
        try {
            activity.startActivity(
                    Intent.createChooser(shareIntent, activity.getText(R.string.share_with)));
        } catch (ActivityNotFoundException e) {
            // This should happen only on faulty androids because normally chooser is always
            // available
            Toast.makeText(activity, R.string.no_application_found_to_open_file, Toast.LENGTH_SHORT)
                    .show();
        }
    }

    public static void copyToClipboard(final XmppActivity activity, final Message message) {
        if (activity.copyTextToClipboard(message.getQuoteableBody(), R.string.message)
                && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(activity, R.string.message_copied_to_clipboard, Toast.LENGTH_SHORT)
                    .show();
        }
    }

	public static boolean copyTextToClipboard(Context context, String text, int labelResId) {
        ClipboardManager mClipBoardManager = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        String label = context.getResources().getString(labelResId);
        if (mClipBoardManager != null) {
            ClipData mClipData = ClipData.newPlainText(label, text);
            mClipBoardManager.setPrimaryClip(mClipData);
            return true;
        }
        return false;
    }

    public static void copyUrlToClipboard(final XmppActivity activity, final Message message) {
        final String url;
        final int resId;
        if (message.isGeoUri()) {
            resId = R.string.location;
            url = message.getRawBody();
        } else if (message.hasFileOnRemoteHost()) {
            resId = R.string.file_url;
            url = message.getFileParams().url;
        } else {
            final Message.FileParams fileParams = message.getFileParams();
            url =
                    (fileParams != null && fileParams.url != null)
                            ? fileParams.url
                            : message.getRawBody().trim();
            resId = R.string.file_url;
        }
        if (activity.copyTextToClipboard(url, resId)
                && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(activity, R.string.url_copied_to_clipboard, Toast.LENGTH_SHORT).show();
        }
    }


    public static void copyLinkToClipboard(final Context context, final String url) {
        final Uri uri = Uri.parse(url);
        if ("xmpp".equals(uri.getScheme())) {
            try {
                final Jid jid = new XmppUri(uri).getJid();
                if (copyTextToClipboard(context, jid.asBareJid().toString(), R.string.account_settings_jabber_id)) {
                    Toast.makeText(context, R.string.jabber_id_copied_to_clipboard, Toast.LENGTH_SHORT).show();
                }
            } catch (final Exception e) { }
        } else {
            if (copyTextToClipboard(context, url, R.string.web_address)) {
                Toast.makeText(context, R.string.url_copied_to_clipboard, Toast.LENGTH_SHORT).show();
            }
        }
    }

    public static void copyLinkToClipboard(final XmppActivity activity, final Message message) {
        final var firstUri = Iterables.getFirst(Linkify.getLinks(message.getBody()), null);
        if (firstUri == null) {
            return;
        }
        final String clip;
        if (SCHEMES_COPY_PATH_ONLY.contains(firstUri.getScheme())) {
            clip = firstUri.getPath();
        } else {
            clip = firstUri.getRaw();
        }
        final @StringRes int label =
                switch (firstUri.getScheme()) {
                    case "http", "https", "gemini" -> R.string.web_address;
                    case "xmpp" -> R.string.account_settings_jabber_id;
                    default -> R.string.uri;
                };
        final @StringRes int toast =
                switch (firstUri.getScheme()) {
                    case "http", "https", "gemini", "web+ap" -> R.string.url_copied_to_clipboard;
                    case "xmpp" -> R.string.jabber_id_copied_to_clipboard;
                    case "tel" -> R.string.copied_phone_number;
                    case "mailto" -> R.string.copied_email_address;
                    default -> R.string.uri_copied_to_clipboard;
                };
        if (activity.copyTextToClipboard(clip, label)
                && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(activity, toast, Toast.LENGTH_SHORT).show();
        }
    }
}
