package com.sofnt.messenger.bubbles;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** One style from assets/sofnt/bubbles/bubbles.json. Units are viewBox units. */
public final class BubbleStyle {
    public String id, name;
    public int vbW, vbH;
    public int nsL, nsT, nsR, nsB;   // nine-slice: fixed corners
    public int ciL, ciT, ciR, ciB;   // where the text may sit
    public boolean nativeTailRight;  // true: tail is on the right in the SVG
    public final List<String> layers = new ArrayList<>();

    public static List<BubbleStyle> parse(String json) throws Exception {
        List<BubbleStyle> out = new ArrayList<>();
        JSONObject styles = new JSONObject(json).getJSONObject("styles");
        JSONArray names = styles.names();
        for (int i = 0; names != null && i < names.length(); i++) {
            JSONObject o = styles.getJSONObject(names.getString(i));
            BubbleStyle s = new BubbleStyle();
            s.id = o.getString("id");
            s.name = o.getString("name");
            s.vbW = o.getJSONObject("viewBox").getInt("width");
            s.vbH = o.getJSONObject("viewBox").getInt("height");
            JSONObject n = o.getJSONObject("nineSlice"), c = o.getJSONObject("contentInsets");
            s.nsL = n.getInt("left"); s.nsT = n.getInt("top"); s.nsR = n.getInt("right"); s.nsB = n.getInt("bottom");
            s.ciL = c.getInt("left"); s.ciT = c.getInt("top"); s.ciR = c.getInt("right"); s.ciB = c.getInt("bottom");
            s.nativeTailRight = "right".equals(o.getJSONObject("tail").getString("nativeSide"));
            JSONArray l = o.getJSONArray("layers");
            for (int k = 0; k < l.length(); k++) {
                s.layers.add(l.getString(k));
            }
            out.add(s);
        }
        return out;
    }
}
