package com.sofnt.messenger.ui;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.EditText;
import android.widget.Toast;
import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.profile.ProfileExtras;
import com.sofnt.messenger.profile.localdata.ProfileData;
import com.sofnt.messenger.profile.localdata.ProfileDataStore;
import org.json.JSONArray;
import org.json.JSONException;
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

    private static String lines(ProfileData data, boolean links) {
        StringBuilder out = new StringBuilder();
        try {
            JSONArray a = new JSONArray(links ? data.socialLinksJson : data.badgesJson);
            for (int i = 0; i < a.length(); i++) {
                if (i > 0) out.append('\n');
                out.append(a.getString(i));
            }
        } catch (JSONException ignored) {
            return "";
        }
        return out.toString();
    }

    public static List<ProfileExtras> rows(BaseFragment f, long target) {
        List<ProfileExtras> result = new ArrayList<>();
        long id = owner(f);
        if (id == 0 || SofntConfig.isStreamerMode()) return result;
        if (target == 0) target = id;
        result.add(new ProfileExtras(ProfileExtras.Tool.NUMBERS, target, getString(R.string.SofntNumbers)));
        if (target != id) {
            String tags = ChatTags.read(f, target);
            result.add(new ProfileExtras(ProfileExtras.Tool.TAGS, target, tags.isEmpty() ?
                    getString(R.string.SofntTagsTitle) : "#" + tags.replace(", ", "  #")));
            org.telegram.tgnet.TLRPC.User user = org.telegram.messenger.MessagesController.getInstance(f.getCurrentAccount()).getUser(target);
            if (user != null && user.contact && !user.bot)
                result.add(new ProfileExtras(ProfileExtras.Tool.PRESENCE, target, getString(R.string.SofntLogTitle)));
            return result;
        }
        ProfileData data = ProfileDataStore.getOwn(id);
        for (boolean links : new boolean[]{false, true}) {
            try {
                result.addAll(ProfileExtras.parse(lines(data, links), links));
            } catch (IllegalArgumentException ignored) {
                // A malformed backup must not break the other section.
            }
        }
        return result;
    }

    public static void edit(BaseFragment f, boolean links) {
        long id = owner(f);
        if (id == 0 || f.getParentActivity() == null) return;
        EditText field = new EditText(f.getParentActivity());
        field.setMinLines(3);
        field.setMaxLines(8);
        field.setText(lines(ProfileDataStore.getOwn(id), links));
        AlertDialog dialog = new AlertDialog.Builder(f.getParentActivity())
                .setTitle(getString(links ? R.string.SofntExtraLinks : R.string.SofntExtraBadges))
                .setMessage(getString(links ? R.string.SofntExtraLinksHelp : R.string.SofntExtraBadgesHelp))
                .setView(field)
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(R.string.Save), null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (id != owner(f)) { dialog.dismiss(); return; }
            JSONArray values = new JSONArray();
            try {
                for (ProfileExtras row : ProfileExtras.parse(field.getText().toString(), links))
                    values.put(row.line());
            } catch (IllegalArgumentException e) {
                field.setError(getString(R.string.SofntExtraInvalid));
                return;
            }
            ProfileDataStore.Editor editor = ProfileDataStore.edit(id);
            if (links) editor.setSocialLinksJson(values.toString());
            else editor.setBadgesJson(values.toString());
            editor.apply();
            dialog.dismiss();
        }));
        f.showDialog(dialog);
    }

    public static void tap(BaseFragment f, ProfileExtras row) {
        if (SofntConfig.isStreamerMode() || f.getParentActivity() == null) return;
        if (row.tool == ProfileExtras.Tool.NUMBERS) { NumberSheet.open(f, row.target); return; }
        if (row.tool == ProfileExtras.Tool.TAGS) { ChatTags.edit(f, row.target); return; }
        if (row.tool == ProfileExtras.Tool.PRESENCE) { ContactLog.show(f, row.target); return; }
        if (row.url == null) { edit(f, false); return; }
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
