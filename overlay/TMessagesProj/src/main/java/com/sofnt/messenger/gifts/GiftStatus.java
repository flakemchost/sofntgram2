package com.sofnt.messenger.gifts;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;

/**
 * The gift shown next to the name, like Telegram's collectible gift status. Only one gift at a time, and only one of the gifts
 * in your own collection. It is remembered as a reference (the gift and the number of the copy), the copy itself stays in the collection.
 * Saved in users/&lt;id&gt;/gift_status.json.
 */
public final class GiftStatus {
    private GiftStatus() {}

    public static final class Ref {
        public final String giftId;
        public final int number;

        public Ref(String giftId, int number) {
            this.giftId = giftId;
            this.number = number;
        }

        public boolean matches(GiftInstance i) {
            return i.giftId.equals(giftId) && i.number == number;
        }
    }

    /**
     * @return the copy that the reference points at, or null when it is not in the collection (it was removed): then there is no status
     */
    public static GiftInstance resolve(Ref ref, List<GiftInstance> collection) {
        if (ref == null) {
            return null;
        }
        for (GiftInstance i : collection) {
            if (ref.matches(i)) {
                return i;
            }
        }
        return null;
    }

    public static String toJson(Ref ref) {
        try {
            return new JSONObject().put("version", 1).put("gift", ref.giftId).put("number", ref.number).toString(2);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    public static Ref parse(String json) throws GiftFormatException {
        try {
            JSONObject o = new JSONObject(json);
            String gift = o.getString("gift");
            int number = o.getInt("number");
            if (!GiftText.isValidId(gift) || number < 1) {
                throw new GiftFormatException("gift_status.json: not a valid reference");
            }
            return new Ref(gift, number);
        } catch (JSONException e) {
            throw new GiftFormatException("gift_status.json: " + e.getMessage());
        }
    }
}
