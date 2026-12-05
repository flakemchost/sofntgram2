package com.sofnt.messenger.ui;

import android.content.Context;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntThemeEdit;
import com.sofnt.messenger.theme.SofntThemeLogic;

import org.telegram.messenger.R;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * FR-50: the rules of the automatic switch. Add, edit, delete, switch on and off, the variant of each rule, the priority (the first rule that fits
 * wins, so the order is the priority), which variant fits now and which rule fired last. The choice is SofntThemeLogic.pickWithRule, the same that
 * SofntThemeRuntime uses. It works while the app is open and does not touch Telegram's own automatic night mode.
 */
public class SofntThemeRulesActivity extends SofntRowsActivity {

    @Override
    protected String screenTitle() {
        return str(R.string.SofntThRules);
    }

    @Override
    protected void build() {
        final SofntFTheme.Theme theme = SofntThemeSession.theme();
        check(str(R.string.SofntThemeAuto), SofntConfig.getBoolean(SofntKeys.THEME_AUTO_SWITCH), on -> {
            SofntConfig.put(SofntKeys.THEME_AUTO_SWITCH, on);
            SofntThemeRuntime.refreshNow();
        });
        shadow();

        Context context = getParentActivity();
        header(str(R.string.SofntThRulesState));
        if (context != null && !theme.rules.isEmpty()) {
            SofntThemeLogic.Pick pick = SofntThemeLogic.pickWithRule(theme, SofntThemeUi.currentContext(context));
            if (pick.variant != null) {
                row(str(R.string.SofntThRuleFitsNow), pick.variant.name + (pick.ruleIndex >= 0 ? " · #" + (pick.ruleIndex + 1) : " · " + str(R.string.SofntThRuleFallback)), null);
            }
        }
        row(str(R.string.SofntThRuleLast), lastText(theme), null);
        shadow();

        header(str(R.string.SofntThRulesList));
        for (int i = 0; i < theme.rules.size(); i++) {
            final int index = i;
            final SofntFTheme.Rule r = theme.rules.get(i);
            SofntFTheme.Variant v = theme.variant(r.use);
            row((i + 1) + ". " + describe(r) + " → " + (v == null ? r.use : v.name), r.enabled ? str(R.string.SofntThOn) : str(R.string.SofntThOff), () -> menu(theme, index, r));
        }
        if (SofntThemeEdit.canAddRule(theme)) {
            row(str(R.string.SofntThRuleAdd), "", () -> presentFragment(new SofntThemeRuleEditActivity(-1)));
        }
        shadow();
        info(str(R.string.SofntThRulesInfo));
    }

    private String lastText(SofntFTheme.Theme theme) {
        long at = SofntConfig.getLong(SofntKeys.THEME_LAST_RULE_AT);
        if (at == 0) {
            return str(R.string.SofntThRuleNever);
        }
        int index = SofntConfig.getInt(SofntKeys.THEME_LAST_RULE);
        String id = SofntConfig.getString(SofntKeys.THEME_LAST_RULE_VARIANT);
        SofntFTheme.Variant v = theme.variant(id);
        String when = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(at));
        return (index >= 0 ? "#" + (index + 1) : str(R.string.SofntThRuleFallback)) + " → " + (v == null ? id : v.name) + " · " + when;
    }

    static String describe(SofntFTheme.Rule r) {
        StringBuilder sb = new StringBuilder();
        add(sb, r.systemDark == null ? null : (r.systemDark ? str2(R.string.SofntThCondSystemDark) : str2(R.string.SofntThCondSystemLight)));
        add(sb, r.batterySaver == null ? null : (r.batterySaver ? str2(R.string.SofntThCondSaverOn) : str2(R.string.SofntThCondSaverOff)));
        add(sb, r.batteryBelow == null ? null : String.format(Locale.US, str2(R.string.SofntThCondBelow), r.batteryBelow));
        add(sb, r.hourFrom == null || r.hourTo == null ? null : String.format(Locale.US, "%02d:00–%02d:00", r.hourFrom, r.hourTo));
        return sb.toString();
    }

    private static void add(StringBuilder sb, String s) {
        if (s != null) {
            if (sb.length() > 0) {
                sb.append(" + ");
            }
            sb.append(s);
        }
    }

    private static String str2(int res) {
        return org.telegram.messenger.LocaleController.getString(res);
    }

    private void menu(SofntFTheme.Theme theme, int index, SofntFTheme.Rule r) {
        CharSequence[] items = {str(R.string.SofntThRuleEdit), r.enabled ? str(R.string.SofntThSwitchOff) : str(R.string.SofntThSwitchOn), str(R.string.SofntThMoveUp),
                str(R.string.SofntThMoveDown), str(R.string.SofntThDelete)};
        SofntThemeDialogs.list(this, (index + 1) + ". " + describe(r), items, which -> {
            switch (which) {
                case 0:
                    presentFragment(new SofntThemeRuleEditActivity(index));
                    return;
                case 1:
                    SofntThemeEdit.setRuleEnabled(theme, index, !r.enabled);
                    break;
                case 2:
                    SofntThemeEdit.moveRule(theme, index, index - 1);
                    break;
                case 3:
                    SofntThemeEdit.moveRule(theme, index, index + 1);
                    break;
                default:
                    SofntThemeEdit.removeRule(theme, index);
                    break;
            }
            SofntThemeRuntime.persistRulesAndReactive(theme);
            refresh();
        });
    }
}
