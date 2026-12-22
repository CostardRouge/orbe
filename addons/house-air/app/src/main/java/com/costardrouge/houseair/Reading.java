package com.costardrouge.houseair;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * One message of the feed: the house, each room and the weather outside. A measure that is missing, not a number
 * or out of any plausible range is NaN, and is never shown.
 */
final class Reading {
    /** Past this age a reading says nothing about now. */
    static final long FRESH_S = 30 * 60;

    static final class Air {
        final String name;
        final double t, rh, co2, pm25;
        /** When the sensor last reported, Unix seconds; 0 when the feed does not say. */
        final long at;

        Air(String name, JSONObject o) {
            this.name = name;
            t = number(o, "t", -60, 70);
            rh = number(o, "rh", 0, 100);
            co2 = number(o, "co2", 200, 20000);
            pm25 = number(o, "pm25", 0, 2000);
            at = o == null ? 0 : o.optLong("maj", 0);
        }

        boolean empty() {
            return Double.isNaN(t) && Double.isNaN(rh) && Double.isNaN(co2) && Double.isNaN(pm25);
        }
    }

    final long at;
    final Air house, outside;
    /** Home Assistant's word for the weather (sunny, cloudy, rainy...), or empty. */
    final String sky;
    final List<Air> rooms = new ArrayList<>();

    private Reading(JSONObject o) {
        at = o.optLong("maj", 0);
        house = new Air("", o.optJSONObject("maison"));
        JSONObject out = o.optJSONObject("dehors");
        outside = new Air("", out);
        String state = out == null || out.isNull("etat") ? "" : out.optString("etat", "");
        sky = state.matches("[a-z-]{1,24}") ? state : "";
        JSONArray list = o.optJSONArray("pieces");
        for (int i = 0; list != null && i < list.length() && i < 24; i++) {
            JSONObject room = list.optJSONObject(i);
            if (room == null) continue;
            String name = room.optString("nom", "").replaceAll("\\p{C}", "").trim();
            if (!name.isEmpty()) rooms.add(new Air(name.length() > 32 ? name.substring(0, 32) : name, room));
        }
    }

    static Reading parse(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        if (o.optInt("v") != 2 || o.optLong("maj", 0) <= 0) throw new JSONException("Not a v2 reading");
        return new Reading(o);
    }

    /** Fresh, allowing a few minutes for a TV clock that runs behind the server's. */
    static boolean fresh(long at, long nowS) {
        return at > nowS - FRESH_S && at < nowS + 5 * 60;
    }

    private static double number(JSONObject o, String key, double min, double max) {
        double d = o == null || o.isNull(key) ? Double.NaN : o.optDouble(key, Double.NaN);
        return d >= min && d <= max ? d : Double.NaN;
    }

    /** Made-up values, for trying the display and for screenshots that show nobody's home. */
    static String demo(long nowS) {
        return "{\"v\":2,\"maj\":" + nowS + ",\"maison\":{\"t\":21.5,\"rh\":48,\"co2\":820,\"pm25\":6},\"pieces\":["
                + "{\"nom\":\"Salon\",\"t\":21.8,\"rh\":47,\"co2\":820,\"pm25\":6,\"maj\":" + nowS + "},"
                + "{\"nom\":\"Chambre\",\"t\":20.4,\"rh\":51,\"co2\":640,\"pm25\":null,\"maj\":" + nowS + "},"
                + "{\"nom\":\"Entrée\",\"t\":21.2,\"rh\":46,\"co2\":null,\"pm25\":null,\"maj\":" + nowS + "}],"
                + "\"dehors\":{\"t\":12,\"etat\":\"cloudy\",\"min\":8,\"max\":14,\"rh\":81}}";
    }
}
