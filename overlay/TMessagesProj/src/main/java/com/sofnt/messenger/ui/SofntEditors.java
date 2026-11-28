package com.sofnt.messenger.ui;

import android.content.Context;
import android.text.InputType;
import android.widget.EditText;

import com.sofnt.messenger.profile.SofntBalances;
import com.sofnt.messenger.profile.SofntPhone;
import com.sofnt.messenger.profile.localdata.ProfileDataStore;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Small dialogs that change values shown in SoFntGram (the real Telegram data is never touched). */
public final class SofntEditors {

    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{3,32}");

    private SofntEditors() {}

    private static long ownId(BaseFragment fragment) {
        return UserConfig.getInstance(fragment.getCurrentAccount()).getClientUserId();
    }

    /** "Change number?" question, then the editor. Used for a long press on the own number. */
    public static void askChangePhone(BaseFragment fragment) {
        ask(fragment, R.string.SofntEditPhoneAsk, () -> editPhone(fragment));
    }

    public static void askChangeUsernames(BaseFragment fragment) {
        ask(fragment, R.string.SofntEditUsernamesAsk, () -> editUsernames(fragment));
    }

    private static void ask(BaseFragment fragment, int titleRes, Runnable yes) {
        Context context = fragment.getParentActivity();
        if (context == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(context, fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(titleRes));
        builder.setMessage(LocaleController.getString(R.string.SofntEditInfo));
        builder.setPositiveButton(LocaleController.getString(R.string.Edit), (dialog, which) -> yes.run());
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        fragment.showDialog(builder.create());
    }

    public static void editPhone(BaseFragment fragment) {
        editPhone(fragment, null);
    }

    private static void editPhone(BaseFragment fragment, String retryText) {
        Context context = fragment.getParentActivity();
        if (context == null) {
            return;
        }
        final long id = ownId(fragment);
        final EditText input = new EditText(context);
        input.setInputType(InputType.TYPE_CLASS_PHONE);
        input.setSingleLine(true);
        input.setHint(LocaleController.getString(R.string.SofntPhoneHint));
        String current = retryText != null ? retryText : SofntPhone.display(SofntPhone.fromStored(ProfileDataStore.getOwn(id).phone));
        if (current != null && !current.isEmpty()) {
            input.setText(current);
            input.setSelection(current.length());
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(context, fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.SofntEditPhone));
        builder.setMessage(LocaleController.getString(R.string.SofntEditPhoneInfo));
        builder.setView(input);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (dialog, which) -> {
            String typed = input.getText().toString();
            String digits = SofntPhone.normalize(typed);
            if (digits == null) {
                android.widget.Toast.makeText(context, LocaleController.getString(R.string.SofntPhoneInvalid), android.widget.Toast.LENGTH_LONG).show();
                editPhone(fragment, typed); // keep what the user typed and ask again
                return;
            }
            ProfileDataStore.edit(id).setPhone(digits).apply();
        });
        builder.setNeutralButton(LocaleController.getString(R.string.SofntReset), (dialog, which) -> ProfileDataStore.edit(id).setPhone(null).apply());
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        fragment.showDialog(builder.create());
    }

    /** Second usernames that exist only in SoFntGram, typed separated by commas or spaces. */
    public static void editUsernames(BaseFragment fragment) {
        Context context = fragment.getParentActivity();
        if (context == null) {
            return;
        }
        final long id = ownId(fragment);
        final EditText input = new EditText(context);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setHint(LocaleController.getString(R.string.SofntUsernamesHint));
        StringBuilder current = new StringBuilder();
        for (String name : ProfileDataStore.getOwn(id).secondUsernames) {
            if (current.length() > 0) {
                current.append(", ");
            }
            current.append('@').append(name);
        }
        input.setText(current.toString());
        input.setSelection(input.getText().length());
        AlertDialog.Builder builder = new AlertDialog.Builder(context, fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.SofntEditUsernames));
        builder.setMessage(LocaleController.getString(R.string.SofntEditUsernamesInfo));
        builder.setView(input);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (dialog, which) -> {
            ProfileDataStore.edit(id).setSecondUsernames(parseUsernames(input.getText().toString())).apply();
        });
        builder.setNeutralButton(LocaleController.getString(R.string.SofntReset), (dialog, which) -> ProfileDataStore.edit(id).setSecondUsernames(new ArrayList<>()).apply());
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        fragment.showDialog(builder.create());
    }

    /** FR-4: Stars shown on this device only. Whole number, empty field = back to the real balance. */
    public static void editStars(BaseFragment fragment) {
        Long cur = ProfileDataStore.getOwn(ownId(fragment)).stars;
        numberDialog(fragment, R.string.SofntEditStars, R.string.SofntEditStarsInfo, InputType.TYPE_CLASS_NUMBER, cur == null ? "" : String.valueOf(cur), text -> {
            final long id = ownId(fragment);
            if (text.isEmpty()) {
                ProfileDataStore.edit(id).setStars(null).apply();
                return true;
            }
            try {
                long v = Long.parseLong(text);
                if (v < 0 || v > 1_000_000_000_000L) {
                    return false;
                }
                ProfileDataStore.edit(id).setStars(v).apply();
                return true;
            } catch (NumberFormatException e) {
                return false;
            }
        }, () -> ProfileDataStore.edit(ownId(fragment)).setStars(null).apply());
    }

    /** FR-5: Gram/TON shown on this device only. Decimal number, empty field = back to the real balance. */
    public static void editTon(BaseFragment fragment) {
        String cur = ProfileDataStore.getOwn(ownId(fragment)).tonBalance;
        numberDialog(fragment, R.string.SofntEditTon, R.string.SofntEditTonInfo, InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL, cur == null ? "" : cur, text -> {
            final long id = ownId(fragment);
            if (text.isEmpty()) {
                ProfileDataStore.edit(id).setTonBalance(null).apply();
                return true;
            }
            String norm = SofntBalances.normalizeTon(text);
            if (norm == null) {
                return false;
            }
            ProfileDataStore.edit(id).setTonBalance(norm).apply();
            return true;
        }, () -> ProfileDataStore.edit(ownId(fragment)).setTonBalance(null).apply());
    }

    /** FR-3: number of gifts shown on the own profile. Empty field = back to the real number. */
    public static void editGifts(BaseFragment fragment) {
        Integer cur = ProfileDataStore.getOwn(ownId(fragment)).giftsCount;
        numberDialog(fragment, R.string.SofntEditGifts, R.string.SofntEditGiftsInfo, InputType.TYPE_CLASS_NUMBER, cur == null ? "" : String.valueOf(cur), text -> {
            final long id = ownId(fragment);
            if (text.isEmpty()) {
                ProfileDataStore.edit(id).setGiftsCount(null).apply();
                return true;
            }
            try {
                int v = Integer.parseInt(text);
                if (v < 0 || v > 1_000_000) {
                    return false;
                }
                ProfileDataStore.edit(id).setGiftsCount(v).apply();
                return true;
            } catch (NumberFormatException e) {
                return false;
            }
        }, () -> ProfileDataStore.edit(ownId(fragment)).setGiftsCount(null).apply());
    }

    private interface Saver {
        /** @return false when the text is not valid (the dialog opens again with the same text) */
        boolean save(String text);
    }

    private static void numberDialog(BaseFragment fragment, int titleRes, int infoRes, int inputType, String current, Saver saver, Runnable reset) {
        Context context = fragment.getParentActivity();
        if (context == null) {
            return;
        }
        final EditText input = new EditText(context);
        input.setInputType(inputType);
        input.setSingleLine(true);
        input.setText(current);
        input.setSelection(current.length());
        AlertDialog.Builder builder = new AlertDialog.Builder(context, fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(titleRes));
        builder.setMessage(LocaleController.getString(infoRes));
        builder.setView(input);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (dialog, which) -> {
            String typed = input.getText().toString().trim();
            if (!saver.save(typed)) {
                android.widget.Toast.makeText(context, LocaleController.getString(R.string.SofntNumberInvalid), android.widget.Toast.LENGTH_LONG).show();
                numberDialog(fragment, titleRes, infoRes, inputType, typed, saver, reset);
            }
        });
        builder.setNeutralButton(LocaleController.getString(R.string.SofntReset), (dialog, which) -> reset.run());
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        fragment.showDialog(builder.create());
    }

    static List<String> parseUsernames(String text) {
        List<String> out = new ArrayList<>();
        for (String part : text.split("[,;\\s]+")) {
            String name = part.startsWith("@") ? part.substring(1) : part;
            if (USERNAME.matcher(name).matches()) {
                boolean duplicate = false;
                for (String have : out) {
                    if (have.equalsIgnoreCase(name)) {
                        duplicate = true;
                        break;
                    }
                }
                if (!duplicate) {
                    out.add(name);
                }
            }
        }
        return out;
    }
}
