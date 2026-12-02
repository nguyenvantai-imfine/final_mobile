package com.example.ck_mobile.utils;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Iterator;
import java.util.Map;

/** Local per-customer shopping cart. Checkout revalidates every line against Firestore. */
public final class ShopCartStore {
    private static final String PREFS = "tdt_shop_cart_v1";
    private static final int MAX_DISTINCT_ITEMS = 4;
    private static final int MAX_QUANTITY_PER_ITEM = 5;

    private ShopCartStore() { }

    public static synchronized Map<String, Integer> getItems(Context context, String uid) {
        LinkedHashMap<String, Integer> result = new LinkedHashMap<>();
        if (context == null || isBlank(uid)) return result;
        String raw = preferences(context).getString(key(uid), "{}");
        try {
            JSONObject object = new JSONObject(raw);
            Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String id = keys.next();
                int quantity = object.optInt(id, 0);
                if (!isBlank(id) && quantity >= 1 && quantity <= MAX_QUANTITY_PER_ITEM) {
                    result.put(id, quantity);
                }
            }
        } catch (JSONException ignored) {
            preferences(context).edit().remove(key(uid)).apply();
        }
        return result;
    }

    public static synchronized boolean add(Context context, String uid, String itemId) {
        if (context == null || isBlank(uid) || isBlank(itemId)) return false;
        Map<String, Integer> items = getItems(context, uid);
        Integer current = items.get(itemId);
        if (current == null && items.size() >= MAX_DISTINCT_ITEMS) return false;
        if (current != null && current >= MAX_QUANTITY_PER_ITEM) return false;
        items.put(itemId, current == null ? 1 : current + 1);
        save(context, uid, items);
        return true;
    }

    public static synchronized void setQuantity(Context context, String uid,
                                                String itemId, int quantity) {
        if (context == null || isBlank(uid) || isBlank(itemId)) return;
        Map<String, Integer> items = getItems(context, uid);
        if (quantity <= 0) items.remove(itemId);
        else if (quantity <= MAX_QUANTITY_PER_ITEM && items.containsKey(itemId)) {
            items.put(itemId, quantity);
        }
        save(context, uid, items);
    }

    public static synchronized void remove(Context context, String uid, String itemId) {
        if (context == null || isBlank(uid) || isBlank(itemId)) return;
        Map<String, Integer> items = getItems(context, uid);
        items.remove(itemId);
        save(context, uid, items);
    }

    public static synchronized int getItemCount(Context context, String uid) {
        int count = 0;
        for (int quantity : getItems(context, uid).values()) count += quantity;
        return count;
    }

    public static synchronized void clear(Context context, String uid) {
        if (context == null || isBlank(uid)) return;
        preferences(context).edit().remove(key(uid)).apply();
    }

    private static void save(Context context, String uid, Map<String, Integer> items) {
        JSONObject object = new JSONObject();
        try {
            for (Map.Entry<String, Integer> item : items.entrySet()) {
                object.put(item.getKey(), item.getValue());
            }
        } catch (JSONException ignored) {
            return;
        }
        preferences(context).edit().putString(key(uid), object.toString()).apply();
    }

    private static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String key(String uid) {
        return "customer_" + uid;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
