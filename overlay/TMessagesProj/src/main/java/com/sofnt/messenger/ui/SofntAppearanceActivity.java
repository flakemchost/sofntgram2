package com.sofnt.messenger.ui;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.exteragram.messenger.appicons.AppIconController;
import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.appearance.BarStyle;
import com.sofnt.messenger.appearance.IconCatalog;
import com.sofnt.messenger.appearance.LauncherPack;
import com.sofnt.messenger.appearance.PersonalIcon;
import com.sofnt.messenger.appearance.SofntBar;
import com.sofnt.messenger.hide.DisguiseManager;

import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.LaunchActivity;

import java.util.Locale;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.runOnUIThread;
import static org.telegram.messenger.LocaleController.getString;

public class SofntAppearanceActivity extends BaseFragment {
    private static final int PICK = 2945;
    private LinearLayout content, colors, tones;
    private TextView[] modes, contrast;
    private TextView first, second, title, apply;
    private ImageView preview;
    private final ImageView[] icons = new ImageView[IconCatalog.ICONS.length];
    private BarStyle bar;
    private int name, icon;
    private String customName, encoded;
    private Bitmap photo;
    private int generation;

    @Override public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(getString(R.string.sofnt_menu_design_statusbar_title));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        ScrollView scroller = new ScrollView(context);
        fragmentView = scroller;
        scroller.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(8), dp(12), dp(28));
        scroller.addView(content);

        bar = BarStyle.parse(SofntConfig.getString(SofntKeys.STATUS_BAR_JSON));
        label(R.string.SofntLookBar, true);
        modes = options(row(), new int[]{R.string.SofntLookStock, R.string.SofntLookSolid, R.string.SofntLookGradient}, true);
        colors = row();
        first = button(colors, 0, v -> edit(Field.FIRST));
        second = button(colors, 0, v -> edit(Field.SECOND));
        tones = row();
        contrast = options(tones, new int[]{R.string.SofntLookAuto, R.string.SofntLookLight, R.string.SofntLookDark}, false);
        label(R.string.SofntLookBarHint, false);
        drawBar();

        label(R.string.SofntLookApp, true);
        LinearLayout head = row();
        preview = new ImageView(context);
        head.addView(preview, dp(54), dp(54));
        title = button(head, 0, v -> chooseName());
        LinearLayout custom = row();
        button(custom, R.string.SofntLookName, v -> edit(Field.NAME));
        button(custom, R.string.SofntLookPhoto, v -> pick());
        LinearLayout line = null;
        for (int i = 0; i < icons.length; i++) {
            if (i % 5 == 0) line = row();
            final int index = i;
            ImageView img = icons[i] = new ImageView(context);
            img.setPadding(dp(6), dp(6), dp(6), dp(6));
            img.setImageResource(IconCatalog.ICONS[i]);
            img.setContentDescription(IconCatalog.TITLES[i]);
            img.setOnClickListener(v -> { ++generation; icon = index + 1; drawApp(); });
            line.addView(img, new LinearLayout.LayoutParams(0, dp(62), 1));
        }
        label(R.string.SofntLookHint, false);
        apply = button(row(), 0, v -> save());
        button(row(), R.string.SofntReset, v -> resetApp());
        loadApp();
        return fragmentView;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(content.getContext());
        r.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(r, -1, -2);
        return r;
    }

    private void label(int id, boolean header) {
        TextView t = new TextView(content.getContext());
        t.setText(getString(id));
        t.setTextSize(header ? 18 : 14);
        t.setTextColor(Theme.getColor(header ? Theme.key_windowBackgroundWhiteBlackText : Theme.key_windowBackgroundWhiteGrayText2));
        t.setPadding(dp(6), dp(header ? 18 : 8), dp(6), dp(10));
        content.addView(t);
    }

    private static GradientDrawable tile(int color, boolean selected) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(12));
        d.setColor(color);
        if (selected) d.setStroke(dp(2), Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
        return d;
    }

    private TextView button(LinearLayout parent, int text, View.OnClickListener click) {
        TextView t = new TextView(parent.getContext());
        t.setGravity(Gravity.CENTER);
        t.setTextSize(14);
        t.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
        t.setMinHeight(dp(48));
        t.setPadding(dp(3), dp(6), dp(3), dp(6));
        t.setBackground(tile(Theme.getColor(Theme.key_windowBackgroundGray), false));
        if (text != 0) t.setText(getString(text));
        t.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(dp(3), dp(3), dp(3), dp(3));
        parent.addView(t, lp);
        return t;
    }

    private TextView[] options(LinearLayout row, int[] names, boolean mode) {
        TextView[] items = new TextView[names.length];
        for (int i = 0; i < names.length; ++i) {
            final int value = i;
            items[i] = button(row, names[i], v -> {
                if (mode) bar.mode = value;
                else bar.tone = value;
                saveBar();
            });
        }
        return items;
    }

    private void select(View[] views, int index, int background) {
        for (int i = 0; i < views.length; i++) {
            views[i].setSelected(i == index);
            views[i].setBackground(tile(background, i == index));
        }
    }

    private void saveBar() {
        if (bar.mode == BarStyle.STOCK) {
            bar = new BarStyle();
            SofntConfig.reset(SofntKeys.STATUS_BAR_JSON);
        } else SofntConfig.put(SofntKeys.STATUS_BAR_JSON, bar.encode());
        if (getParentActivity() instanceof LaunchActivity) SofntBar.refresh((LaunchActivity) getParentActivity());
        drawBar();
    }

    private static String hex(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xffffff);
    }

    private void swatch(TextView view, int color) {
        view.setBackground(tile(color, false));
        view.setTextColor(Color.luminance(color) > .18 ? Color.BLACK : Color.WHITE);
        view.setText(hex(color));
    }

    private void drawBar() {
        int bg = Theme.getColor(Theme.key_windowBackgroundGray);
        select(modes, bar.mode, bg);
        select(contrast, bar.tone, bg);
        colors.setVisibility(bar.mode == BarStyle.STOCK ? View.GONE : View.VISIBLE);
        tones.setVisibility(colors.getVisibility());
        second.setVisibility(bar.mode == BarStyle.GRADIENT ? View.VISIBLE : View.GONE);
        swatch(first, bar.first);
        swatch(second, bar.second);
    }

    private enum Field { FIRST, SECOND, NAME }

    private void edit(Field field) {
        boolean rename = field == Field.NAME, start = field == Field.FIRST;
        EditText input = new EditText(getParentActivity());
        input.setSingleLine();
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(rename ? 32 : 7)});
        input.setText(rename ? customName : hex(start ? bar.first : bar.second));
        input.selectAll();
        AlertDialog dialog = new AlertDialog.Builder(getParentActivity())
                .setTitle(rename ? getString(R.string.SofntLookName) : "#RRGGBB")
                .setView(input).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            if (rename) {
                if (value.isEmpty()) { input.setError(getString(R.string.SofntLookName)); return; }
                name = -1;
                customName = value;
                drawApp();
            } else {
                if (!value.matches("#?[0-9a-fA-F]{6}")) {
                    input.setError(getString(R.string.SofntPingColorBad));
                    return;
                }
                int rgb = Color.parseColor(value.startsWith("#") ? value : "#" + value);
                if (start) bar.first = rgb;
                else bar.second = rgb;
                saveBar();
            }
            dialog.dismiss();
        });
    }

    private void chooseName() {
        new AlertDialog.Builder(getParentActivity()).setTitle(getString(R.string.SofntLookApp))
                .setSingleChoiceItems(IconCatalog.NAMES, name, (dialog, index) -> {
                    name = index;
                    drawApp();
                    dialog.dismiss();
                }).show();
    }

    private void pick() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), PICK);
        } catch (RuntimeException e) { message(R.string.SofntLookBadPhoto); }
    }

    @Override public void onActivityResultFragment(int code, int result, Intent data) {
        if (code != PICK || result != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        Context app = content.getContext().getApplicationContext();
        int ticket = ++generation;
        Utilities.globalQueue.postRunnable(() -> {
            try {
                Bitmap bitmap = PersonalIcon.read(app, uri);
                String png = PersonalIcon.encode(bitmap);
                runOnUIThread(() -> {
                    if (ticket != generation || getParentActivity() == null) return;
                    photo = bitmap;
                    encoded = png;
                    icon = -1;
                    drawApp();
                });
            } catch (Exception e) {
                runOnUIThread(() -> { if (ticket == generation) message(R.string.SofntLookBadPhoto); });
            }
        });
    }

    private void message(int id) {
        if (getParentActivity() != null) Toast.makeText(getParentActivity(), getString(id), Toast.LENGTH_LONG).show();
    }

    private void loadApp() {
        name = SofntConfig.getInt(SofntKeys.APP_NAME_INDEX);
        icon = SofntConfig.getInt(SofntKeys.APP_ICON_INDEX);
        customName = SofntConfig.getString(SofntKeys.CUSTOM_APP_NAME);
        photo = PersonalIcon.custom();
        encoded = SofntConfig.getString(SofntKeys.CUSTOM_APP_ICON);
        if (name < -1 || name >= IconCatalog.NAMES.length || (name == -1 && (customName.trim().isEmpty() || customName.length() > 32))) name = 0;
        if (icon < -1 || icon > icons.length || (icon == -1 && photo == null)) icon = 0;
        drawApp();
    }

    private void drawApp() {
        if (icon == 0 && name != 0) icon = 1;
        title.setText((name < 0 ? customName : IconCatalog.NAMES[name]) + "  ▾");
        if (icon == -1) preview.setImageBitmap(photo);
        else preview.setImageResource(icon == 0 ? R.mipmap.ic_launcher : IconCatalog.ICONS[icon - 1]);
        select(icons, icon - 1, Color.TRANSPARENT);
        apply.setText(getString(name < 0 || icon < 0 ? R.string.SofntLookPin : R.string.SofntLookApply));
    }

    private void save() {
        Activity a = getParentActivity();
        if (a == null) return;
        ++generation;
        if (name < 0 || icon < 0) {
            SofntConfig.put(SofntKeys.APP_NAME_INDEX, name);
            SofntConfig.put(SofntKeys.APP_ICON_INDEX, icon);
        }
        if (name == -1) SofntConfig.put(SofntKeys.CUSTOM_APP_NAME, customName);
        if (icon == -1) SofntConfig.put(SofntKeys.CUSTOM_APP_ICON, encoded);
        if (name >= 0 && icon >= 0) {
            AppIconController.setIcon(icon == 0 ? AppIconController.getDefaultIcon() :
                    AppIconController.findById(LauncherPack.id(name, icon - 1)));
        } else if (DisguiseManager.isEnabled() || SofntConfig.getBoolean(SofntKeys.HIDE_ICON_HIDDEN)) {
            message(R.string.SofntLookHidden);
        } else if (!PersonalIcon.pin(a, PersonalIcon.title(), PersonalIcon.picture(a))) {
            message(R.string.SofntLookNoPin);
        }
        refreshApp(a);
        drawApp();
    }

    private void resetApp() {
        ++generation;
        SofntConfig.reset(SofntKeys.APP_ICON_INDEX);
        SofntConfig.reset(SofntKeys.APP_NAME_INDEX);
        SofntConfig.reset(SofntKeys.CUSTOM_APP_ICON);
        SofntConfig.reset(SofntKeys.CUSTOM_APP_NAME);
        AppIconController.setIcon(AppIconController.getDefaultIcon());
        Activity a = getParentActivity();
        if (!DisguiseManager.isEnabled()) a.setTaskDescription(new ActivityManager.TaskDescription(IconCatalog.NAMES[0], (Bitmap) null));
        refreshApp(a);
        loadApp();
    }

    private void refreshApp(Activity activity) {
        DisguiseManager.applyToActivity(activity);
        DisguiseManager.updateWidgets(activity);
    }
}
