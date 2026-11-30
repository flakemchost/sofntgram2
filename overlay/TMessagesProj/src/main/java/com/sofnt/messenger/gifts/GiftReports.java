package com.sofnt.messenger.gifts;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Arrays;

/**
 * Reports ("Пожаловаться") on a gift or on its author. Until the server exists a report is only saved on the device, with the status
 * "queued"; the server will take the queue when it comes. The rules here are the same that the server will use:
 * you cannot report yourself, one report per gift or author until it is handled, and at most 20 reports a day.
 */
public final class GiftReports {
    private GiftReports() {}

    public static final String TARGET_GIFT = "gift";
    public static final String TARGET_AUTHOR = "author";

    public static final String STATUS_QUEUED = "queued";   // waits for the server
    public static final String STATUS_SENT = "sent";

    /** The reasons a person can choose from. The screens show them in the user's language. */
    public static final List<String> REASONS = Arrays.asList("spam", "inappropriate", "copyright", "scam", "other");

    public static final int COMMENT_MAX = 300;
    public static final int MAX_PER_DAY = 20;
    public static final long DAY_SECONDS = 24L * 60 * 60;

    public static final class Report {
        public final String id;
        public final long reporterId;
        public final String target;     // gift or author
        public final String giftId;     // the gift reported, or the gift the reported author made
        public final long authorId;
        public final int number;        // the variant that was open when the report was made, 0 when none
        public final String reason;
        public final String comment;
        public final long createdAt;    // unix seconds
        public final String status;

        public Report(String id, long reporterId, String target, String giftId, long authorId, int number,
                      String reason, String comment, long createdAt, String status) {
            this.id = id;
            this.reporterId = reporterId;
            this.target = target;
            this.giftId = giftId;
            this.authorId = authorId;
            this.number = number;
            this.reason = reason;
            this.comment = comment == null ? "" : comment;
            this.createdAt = createdAt;
            this.status = status;
        }
    }

    /**
     * Checks a new report against the ones already made.
     * @return null when it can be saved, otherwise a code: report_self, report_reason_invalid, report_target_invalid,
     *         report_comment_too_long, report_duplicate, report_rate_limit
     */
    public static String validate(Report r, List<Report> existing, long nowSeconds) {
        if (!TARGET_GIFT.equals(r.target) && !TARGET_AUTHOR.equals(r.target)) {
            return "report_target_invalid";
        }
        if (r.reporterId <= 0 || r.authorId <= 0 || !GiftText.isValidId(r.giftId)) {
            return "report_target_invalid";
        }
        if (r.reporterId == r.authorId) {
            return "report_self";
        }
        if (!REASONS.contains(r.reason)) {
            return "report_reason_invalid";
        }
        if (r.comment.length() > COMMENT_MAX) {
            return "report_comment_too_long";
        }
        int lastDay = 0;
        for (Report e : existing) {
            if (e.reporterId != r.reporterId) {
                continue;
            }
            if (nowSeconds - e.createdAt < DAY_SECONDS) {
                lastDay++;
            }
            boolean same = e.target.equals(r.target)
                    && (TARGET_GIFT.equals(r.target) ? e.giftId.equals(r.giftId) : e.authorId == r.authorId);
            if (same && STATUS_QUEUED.equals(e.status)) {
                return "report_duplicate";
            }
        }
        if (lastDay >= MAX_PER_DAY) {
            return "report_rate_limit";
        }
        return null;
    }

    // ------------------------------------------------------------------ the file users/<id>/reports.json

    public static List<Report> parse(String json) throws GiftFormatException {
        try {
            JSONObject o = new JSONObject(json);
            JSONArray arr = o.optJSONArray("reports");
            if (arr == null) {
                throw new GiftFormatException("reports.json: \"reports\" is missing");
            }
            List<Report> out = new ArrayList<>(arr.length());
            for (int i = 0; i < arr.length(); i++) {
                JSONObject r = arr.getJSONObject(i);
                out.add(new Report(r.getString("id"), r.getLong("reporter"), r.getString("target"), r.getString("gift"),
                        r.getLong("author"), r.optInt("number", 0), r.getString("reason"), r.optString("comment", ""),
                        r.optLong("created_at", 0), r.optString("status", STATUS_QUEUED)));
            }
            return out;
        } catch (JSONException e) {
            throw new GiftFormatException("reports.json: " + e.getMessage());
        }
    }

    public static String toJson(List<Report> reports) {
        try {
            JSONObject o = new JSONObject();
            o.put("version", 1);
            JSONArray arr = new JSONArray();
            for (Report r : reports) {
                arr.put(new JSONObject().put("id", r.id).put("reporter", r.reporterId).put("target", r.target).put("gift", r.giftId)
                        .put("author", r.authorId).put("number", r.number).put("reason", r.reason).put("comment", r.comment)
                        .put("created_at", r.createdAt).put("status", r.status));
            }
            o.put("reports", arr);
            return o.toString(2);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }
}
