package com.sofnt.messenger.ui;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.profile.ProfileExtras;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BaseFragment;
import java.util.ArrayList;
import java.util.List;
import static org.telegram.messenger.LocaleController.getString;

public final class SofntProfileExtras {
    private static long owner(BaseFragment f) {
        return UserConfig.getInstance(f.getCurrentAccount()).getClientUserId();
    }

    public static List<ProfileExtras> rows(BaseFragment f, long target) {
        List<ProfileExtras> result = new ArrayList<>();
        long id = owner(f);
        if (id == 0 || SofntConfig.isStreamerMode()) return result;
        if (target == 0) target = id;
        result.add(new ProfileExtras(ProfileExtras.Tool.NUMBERS, target, getString(R.string.SofntNumbers)));
        if (target != id) {
            result.add(new ProfileExtras(ProfileExtras.Tool.TAGS, target, getString(R.string.SofntTagsTitle)));
            org.telegram.tgnet.TLRPC.User user = org.telegram.messenger.MessagesController.getInstance(f.getCurrentAccount()).getUser(target);
            if (user != null && user.contact && !user.bot)
                result.add(new ProfileExtras(ProfileExtras.Tool.PRESENCE, target, getString(R.string.SofntLogTitle)));
            return result;
        }
        return result;
    }

    public static void tap(BaseFragment f, ProfileExtras row) {
        if (SofntConfig.isStreamerMode() || f.getParentActivity() == null) return;
        if (row.tool == ProfileExtras.Tool.NUMBERS) { NumberSheet.open(f, row.target); return; }
        if (row.tool == ProfileExtras.Tool.TAGS) { ChatTags.edit(f, row.target); return; }
        if (row.tool == ProfileExtras.Tool.PRESENCE) { ContactLog.show(f, row.target); return; }
        if (row.url == null) { f.presentFragment(new LookActivity(3)); return; }
        f.showDialog(new AlertDialog.Builder(f.getParentActivity())
                .setTitle(row.label).setMessage(row.url)
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(R.string.SofntExtraOpen), (d, which) -> {
                    try {
                        f.getParentActivity().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(row.url))
                                .addCategory(Intent.CATEGORY_BROWSABLE));
                    } catch (android.content.ActivityNotFoundException | SecurityException e) {
                        Toast.makeText(((AlertDialog) d).getContext(), getString(R.string.SofntExtraFailed), Toast.LENGTH_SHORT).show();
                    }
                }).create());
    }
}
