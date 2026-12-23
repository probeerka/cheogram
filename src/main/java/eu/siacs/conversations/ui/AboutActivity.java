package eu.siacs.conversations.ui;

import static eu.siacs.conversations.ui.XmppActivity.configureActionBar;

import android.os.Bundle;
import android.text.SpannableString;
import android.text.method.LinkMovementMethod;
import androidx.databinding.DataBindingUtil;
import de.gultsch.common.Linkify;
import eu.siacs.conversations.BuildConfig;
import eu.siacs.conversations.R;
import eu.siacs.conversations.databinding.ActivityAboutBinding;
import eu.siacs.conversations.ui.text.FixedURLSpan;

public class AboutActivity extends ActionBarActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final ActivityAboutBinding binding =
                DataBindingUtil.setContentView(this, R.layout.activity_about);
        final var aboutMessage = new StringBuilder(getString(R.string.pref_about_message));
        // CI builds carry the branch name and build number; local builds (build
        // number 0) have nothing meaningful to show
        if (BuildConfig.BUILD_NUMBER > 0) {
            aboutMessage
                    .append("\n\nBranch: ")
                    .append(BuildConfig.GIT_BRANCH)
                    .append("\nBuild: #")
                    .append(BuildConfig.BUILD_NUMBER);
        }
        final var text = new SpannableString(aboutMessage.toString());
        Linkify.addLinks(text);
        FixedURLSpan.fix(text);
        binding.about.setText(text);
        binding.about.setMovementMethod(LinkMovementMethod.getInstance());
        Activities.setStatusAndNavigationBarColors(this, binding.getRoot());

        setSupportActionBar(binding.toolbar);
        configureActionBar(getSupportActionBar());
        setTitle(getString(R.string.title_activity_about_x, getString(R.string.app_name)));
    }
}
