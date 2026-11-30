package com.sofnt.messenger.ui;

import android.content.Context;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import com.sofnt.messenger.gifts.Gift;
import com.sofnt.messenger.gifts.GiftReports;
import com.sofnt.messenger.gifts.LocalGiftRepository;
import com.sofnt.messenger.gifts.app.SofntGifts;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * "Report": what (the gift or its author), why, and an optional comment. For now the report is saved on the device and waits
 * for the server, which will hand the queue to the moderators.
 */
public final class SofntGiftReportFlow {
    private SofntGiftReportFlow() {}

    private static String s(int res) {
        return LocaleController.getString(res);
    }

    /** You cannot report your own gift. */
    public static boolean canReport(BaseFragment f, Gift g) {
        return g.authorId != UserConfig.getInstance(f.getCurrentAccount()).getClientUserId();
    }

    /** @param number the variant that is open (0 when the gift itself is open) */
    public static void start(BaseFragment f, Gift g, int number) {
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(s(R.string.SofntReportWhat));
        b.setItems(new CharSequence[]{s(R.string.SofntReportGift), s(R.string.SofntReportAuthor)},
                (dialog, which) -> chooseReason(f, g, number, which == 0 ? GiftReports.TARGET_GIFT : GiftReports.TARGET_AUTHOR));
        f.showDialog(b.create());
    }

    private static void chooseReason(BaseFragment f, Gift g, int number, String target) {
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        CharSequence[] labels = new CharSequence[GiftReports.REASONS.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = reasonText(GiftReports.REASONS.get(i));
        }
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(s(R.string.SofntReportWhy));
        b.setItems(labels, (dialog, which) -> askComment(f, g, number, target, GiftReports.REASONS.get(which)));
        f.showDialog(b.create());
    }

    private static String reasonText(String reason) {
        switch (reason) {
            case "spam":
                return s(R.string.SofntReasonSpam);
            case "inappropriate":
                return s(R.string.SofntReasonInappropriate);
            case "copyright":
                return s(R.string.SofntReasonCopyright);
            case "scam":
                return s(R.string.SofntReasonScam);
            default:
                return s(R.string.SofntReasonOther);
        }
    }

    private static void askComment(BaseFragment f, Gift g, int number, String target, String reason) {
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        final EditText input = new EditText(context);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setHint(s(R.string.SofntReportCommentHint));
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(GiftReports.COMMENT_MAX)});
        input.setMinLines(2);
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(reasonText(reason));
        b.setView(input);
        b.setPositiveButton(s(R.string.SofntReportSend), (dialog, which) -> save(f, g, number, target, reason, input.getText().toString().trim()));
        b.setNegativeButton(s(R.string.Cancel), null);
        f.showDialog(b.create());
    }

    private static void save(BaseFragment f, Gift g, int number, String target, String reason, String comment) {
        final long own = UserConfig.getInstance(f.getCurrentAccount()).getClientUserId();
        Utilities.globalQueue.postRunnable(() -> {
            LocalGiftRepository repo = SofntGifts.repo();
            List<GiftReports.Report> made = repo.readReports(own);
            long now = System.currentTimeMillis() / 1000;
            GiftReports.Report report = new GiftReports.Report(UUID.randomUUID().toString(), own, target, g.id, g.authorId, number,
                    reason, comment, now, GiftReports.STATUS_QUEUED);
            String problem = GiftReports.validate(report, made, now);
            if (problem == null) {
                made.add(report);
                try {
                    repo.writeReports(own, made);
                } catch (IOException e) {
                    problem = "report_failed";
                }
            }
            final int message;
            if (problem == null) {
                message = R.string.SofntReportSaved;
            } else if (problem.equals("report_duplicate")) {
                message = R.string.SofntReportDuplicate;
            } else if (problem.equals("report_rate_limit")) {
                message = R.string.SofntReportLimit;
            } else {
                message = R.string.SofntReportFailed;
            }
            AndroidUtilities.runOnUIThread(() -> {
                Context context = f.getParentActivity();
                if (context != null) {
                    Toast.makeText(context, s(message), Toast.LENGTH_LONG).show();
                }
            });
        });
    }
}
