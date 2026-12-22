package eu.siacs.conversations.ui.util;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.util.Log;
import android.widget.Toast;

import java.io.File;
import java.util.List;

import eu.siacs.conversations.Config;
import eu.siacs.conversations.R;
import eu.siacs.conversations.entities.DownloadableFile;
import eu.siacs.conversations.persistance.FileBackend;

public class ViewUtil {

    public static void view(Context context, Attachment attachment) {
        // TODO: accept displayName
        File file = new File(attachment.getUri().getPath());
        final String mime = attachment.getMime() == null ? "*/*" : attachment.getMime();
        view(context, file, mime, file.getName(), null);
    }

    public static void view (Context context, DownloadableFile file, final String displayName) {
        view(context, file, displayName, null);
    }

    public static void view (Context context, DownloadableFile file, final String displayName, final String uuid) {
        if (!file.exists()) {
            Toast.makeText(context, R.string.file_deleted, Toast.LENGTH_SHORT).show();
            return;
        }
        String mime = file.getMimeType();
        if (mime == null) {
            mime = "*/*";
        }
        view(context, file, mime, displayName, uuid);
    }

    private static void view(Context context, File file, String mime, final String displayName, final String uuid) {
        Log.d(Config.LOGTAG,"viewing "+file.getAbsolutePath()+" "+mime);
        final Intent openIntent = new Intent(Intent.ACTION_VIEW);
        final Uri uri;
        try {
            final var builder = FileBackend.getUriForFile(context, file, displayName).buildUpon();
            if (uuid != null) {
                // allows Conversations/Cheogram to detect the file as its own when the
                // URI comes back in through the share sheet and reuse the storage location
                builder.appendQueryParameter("uuid", uuid);
            }
            uri = builder.build();
        } catch (SecurityException e) {
            Log.d(Config.LOGTAG, "No permission to access " + file.getAbsolutePath(), e);
            Toast.makeText(context, context.getString(R.string.no_permission_to_access_x, file.getAbsolutePath()), Toast.LENGTH_SHORT).show();
            return;
        }
        openIntent.setDataAndType(uri, mime);
        openIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        try {
            context.startActivity(openIntent);
        } catch (final ActivityNotFoundException e) {
            Toast.makeText(context, R.string.no_application_found_to_open_file, Toast.LENGTH_SHORT).show();
        }
    }

}
