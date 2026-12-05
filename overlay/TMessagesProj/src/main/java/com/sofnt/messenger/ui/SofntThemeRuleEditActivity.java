package com.sofnt.messenger.ui;

import android.content.Context;
import android.widget.Toast;

import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntThemeEdit;

import org.telegram.messenger.R;

import java.util.Locale;

/** FR-50: one rule: the look to switch to, and the conditions (all that are set must hold): system theme, energy saver, charge, time window (also over midnight). */
public class SofntThemeRuleEditActivity extends SofntRowsActivity {

    private final int index;
    private SofntFTheme.Rule rule;

    /** @param index -1 = a new rule */
    public SofntThemeRuleEditActivity(int index) {
        this.index = index;
    }

    @Override
    protected String screenTitle() {
        return index < 0 ? str(R.string.SofntThRuleAdd) : str(R.string.SofntThRuleEdit);
    }

    @Override
    protected void build() {
        final SofntFTheme.Theme theme = SofntThemeSession.theme();
        if (rule == null) {
            if (index >= 0 && index < theme.rules.size()) {
                rule = SofntThemeEdit.copyRule(theme.rules.get(index));
            } else {
                rule = new SofntFTheme.Rule();
                rule.use = theme.variants.get(0).id;
                rule.systemDark = true;
            }
        }
        final SofntFTheme.Rule r = rule;
        SofntFTheme.Variant v = theme.variant(r.use);
        header(str(R.string.SofntThRuleVariant));
        row(str(R.string.SofntThRuleUse), v == null ? r.use : v.name, () -> {
            CharSequence[] names = new CharSequence[theme.variants.size()];
            for (int i = 0; i < names.length; i++) {
                names[i] = theme.variants.get(i).name + " · " + SofntThemeFiles.modeName(theme.variants.get(i).mode);
            }
            SofntThemeDialogs.list(this, str(R.string.SofntThRuleUse), names, which -> {
                r.use = theme.variants.get(which).id;
                refresh();
            });
        });
        shadow();
        header(str(R.string.SofntThRuleConditions));
        row(str(R.string.SofntThCondSystem), r.systemDark == null ? str(R.string.SofntThAny) : r.systemDark ? str(R.string.SofntThCondSystemDark) : str(R.string.SofntThCondSystemLight), () ->
                SofntThemeDialogs.list(this, str(R.string.SofntThCondSystem), new CharSequence[]{str(R.string.SofntThAny), str(R.string.SofntThCondSystemDark), str(R.string.SofntThCondSystemLight)}, which -> {
                    r.systemDark = which == 0 ? null : which == 1;
                    refresh();
                }));
        row(str(R.string.SofntThCondSaver), r.batterySaver == null ? str(R.string.SofntThAny) : r.batterySaver ? str(R.string.SofntThCondSaverOn) : str(R.string.SofntThCondSaverOff), () ->
                SofntThemeDialogs.list(this, str(R.string.SofntThCondSaver), new CharSequence[]{str(R.string.SofntThAny), str(R.string.SofntThCondSaverOn), str(R.string.SofntThCondSaverOff)}, which -> {
                    r.batterySaver = which == 0 ? null : which == 1;
                    refresh();
                }));
        check(str(R.string.SofntThCondCharge), r.batteryBelow != null, on -> r.batteryBelow = on ? Integer.valueOf(20) : null);
        if (r.batteryBelow != null) {
            slider(str(R.string.SofntThCondChargeBelow), 5, 95, r.batteryBelow, "%", p -> r.batteryBelow = p);
        }
        check(str(R.string.SofntThCondTime), r.hourFrom != null, on -> {
            r.hourFrom = on ? Integer.valueOf(22) : null;
            r.hourTo = on ? Integer.valueOf(6) : null;
        });
        if (r.hourFrom != null && r.hourTo != null) {
            slider(str(R.string.SofntThCondFrom), 0, 23, r.hourFrom, ":00", p -> r.hourFrom = p);
            slider(str(R.string.SofntThCondTo), 0, 23, r.hourTo, ":00", p -> r.hourTo = p);
            if (SofntThemeEdit.overMidnight(r)) {
                info(String.format(Locale.US, str(R.string.SofntThCondOverMidnight), r.hourFrom, r.hourTo));
            }
        }
        shadow();
        row(str(R.string.SofntThRuleSave), "", () -> save(theme, r));
        info(str(R.string.SofntThRuleInfo));
    }

    private void save(SofntFTheme.Theme theme, SofntFTheme.Rule r) {
        String problem = SofntThemeEdit.validateRule(theme, r);
        if (problem != null) {
            Context c = getParentActivity();
            if (c != null) {
                int res = "no_variant".equals(problem) ? R.string.SofntThRuleErrVariant : "bad_hours".equals(problem) ? R.string.SofntThRuleErrHours : R.string.SofntThRuleErrCondition;
                Toast.makeText(c, str(res), Toast.LENGTH_LONG).show();
            }
            return;
        }
        boolean ok = index >= 0 ? SofntThemeEdit.replaceRule(theme, index, r) : SofntThemeEdit.addRule(theme, r);
        if (ok) {
            SofntThemeRuntime.persistRulesAndReactive(theme);
            finishFragment();
        }
    }
}
