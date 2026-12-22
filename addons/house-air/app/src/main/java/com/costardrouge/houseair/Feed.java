package com.costardrouge.houseair;

import android.content.Context;
import android.os.SystemClock;

import org.json.JSONException;

import java.io.IOException;
import java.security.GeneralSecurityException;

import javax.net.ssl.SSLException;

/** The last reading, asked for again at most once a minute however often Home wants it. Blocking: never on the main thread. */
final class Feed {
    static final int OK = 0, NOT_SET = 1, REFUSED = 2, NOT_ALLOWED = 3, TLS = 4, UNREACHABLE = 5, NOTHING = 6, PAYLOAD = 7;
    private static final long EVERY_MS = 55_000;

    /** What the last try gave: a problem, and the last good message, which can be from an earlier try. */
    static final class Result {
        final int problem;
        final String json;

        Result(int problem, String json) {
            this.problem = problem;
            this.json = json;
        }
    }

    private static long triedAt = -EVERY_MS;   // elapsedRealtime of the last try
    private static int lastProblem = OK;
    private static volatile boolean changed;

    private Feed() {
    }

    static synchronized Result get(Context context, boolean now) {
        Store store = new Store(context);
        if (store.demo()) return new Result(OK, Reading.demo(System.currentTimeMillis() / 1000));
        if (!store.ready()) return new Result(NOT_SET, null);
        if (changed) {
            changed = false;
            now = true;
        }
        if (now || SystemClock.elapsedRealtime() - triedAt >= EVERY_MS) {
            lastProblem = fetch(store);
            triedAt = SystemClock.elapsedRealtime();
        }
        return new Result(lastProblem, store.prefs.getString("last", null));
    }

    /** The settings changed: the next reader asks the broker. Not synchronized: the main thread must not wait for a read. */
    static void changed() {
        changed = true;
    }

    private static int fetch(Store store) {
        try {
            String json = Mqtt.read(store.host(), store.port(), store.user(), store.password(), Store.TOPIC);
            Reading.parse(json);
            store.prefs.edit().putString("last", json).apply();
            return OK;
        } catch (Mqtt.Refusal e) {
            return e.reason == Mqtt.REFUSED ? REFUSED : e.reason == Mqtt.NOT_ALLOWED ? NOT_ALLOWED : NOTHING;
        } catch (SSLException e) {
            return TLS;
        } catch (IOException e) {
            return UNREACHABLE;
        } catch (JSONException e) {
            return PAYLOAD;
        } catch (GeneralSecurityException e) {
            return NOT_SET;   // the Keystore lost the key (a reset): the password has to be typed again
        }
    }
}
