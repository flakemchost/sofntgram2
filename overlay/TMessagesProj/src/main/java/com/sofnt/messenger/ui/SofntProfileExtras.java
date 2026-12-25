package com.sofnt.messenger.ui;

import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.profile.ProfileExtras;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;
import java.util.List;
import static org.telegram.messenger.LocaleController.getString;

public final class SofntProfileExtras {
    public static List<ProfileExtras> rows(BaseFragment f, long target) {
        // Contact actions live on the status and in the tag browser.
        return java.util.Collections.emptyList();
    }

    public static void tap(BaseFragment f, ProfileExtras row) {
        if (SofntConfig.isStreamerMode() || f.getParentActivity() == null) return;
        if (row.tool == ProfileExtras.Tool.TAGS) { ChatTags.edit(f, row.target); return; }
        if (row.tool == ProfileExtras.Tool.PRESENCE) { ContactLog.show(f, row.target); return; }
        if (row.url == null) { f.presentFragment(new LookActivity(3)); return; }
        f.showDialog(new ProfileSheet.Builder(f.getParentActivity())
                .setTitle(row.label).setMessage(row.url)
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(R.string.SofntExtraOpen), (d, which) -> {
                    try {
                        f.getParentActivity().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(row.url))
                                .addCategory(Intent.CATEGORY_BROWSABLE));
                    } catch (android.content.ActivityNotFoundException | SecurityException e) {
                        Toast.makeText(((ProfileSheet) d).getContext(), getString(R.string.SofntExtraFailed), Toast.LENGTH_SHORT).show();
                    }
                }).create());
    }
}
