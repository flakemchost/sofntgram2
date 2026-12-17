package com.sofnt.messenger.gifts.app;

import com.sofnt.messenger.gifts.GiftInstance;
import com.sofnt.messenger.gifts.LocalGiftRepository;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * SoFNTgram gifts in a profile. The profile of Telegram asks this class which gifts a user has and puts them first
 * in the Gifts tab, before Telegram's own ones. Until the server exists only the collection saved on this device is known,
 * which is the one of the account owner. Main thread only (the files are read off it).
 */
public final class SofntProfileGifts {
    private SofntProfileGifts() {}

    private static final Map<Long, List<GiftInstance>> INSTANCES = new HashMap<>();
    private static final Map<Long, List<GiftCardData>> CARDS = new HashMap<>();
    private static final Map<Long, List<Runnable>> WAITING = new HashMap<>();
    private static final Map<Long, Integer> GENERATION = new HashMap<>();

    /** Does this user have SoFNTgram gifts? Decides whether the Gifts tab exists. */
    public static boolean has(long userId) {
        return count(userId) > 0;
    }

    public static int count(long userId) {
        return instances(userId).size() + SofntNftGifts.count(userId);
    }

    /** The collection of a user, newest first. The file is small, so it is read right away the first time. */
    private static List<GiftInstance> instances(long userId) {
        List<GiftInstance> list = INSTANCES.get(userId);
        if (list == null) {
            list = new ArrayList<>(SofntGifts.repo().readCollection(userId));
            Collections.sort(list, (a, b) -> Long.compare(b.addedAt, a.addedAt));
            INSTANCES.put(userId, list);
        }
        return list;
    }

    /**
     * The cards to show. Returns null while they are being prepared (off the main thread) and runs onLoaded when they are ready,
     * ask again then.
     */
    public static List<GiftCardData> cards(long userId, Runnable onLoaded) {
        List<GiftCardData> cached = CARDS.get(userId);
        if (cached != null) {
            return cached;
        }
        List<Runnable> waiting = WAITING.get(userId);
        if (waiting != null) {
            if (onLoaded != null) {
                waiting.add(onLoaded);
            }
            return null;
        }
        waiting = new ArrayList<>();
        if (onLoaded != null) {
            waiting.add(onLoaded);
        }
        WAITING.put(userId, waiting);
        final int generation = generation(userId);
        final List<GiftInstance> snapshot = new ArrayList<>(instances(userId));
        Utilities.globalQueue.postRunnable(() -> {
            LocalGiftRepository repo = SofntGifts.repo();
            List<GiftCardData> built = new ArrayList<>();
            for (GiftInstance i : snapshot) {
                built.add(GiftCardData.forInstance(repo, i));
            }
            AndroidUtilities.runOnUIThread(() -> {
                List<Runnable> done = WAITING.remove(userId);
                if (generation == generation(userId)) {
                    CARDS.put(userId, built); // otherwise the collection changed meanwhile: the waiting ones ask again
                }
                if (done != null) {
                    for (Runnable r : done) {
                        r.run();
                    }
                }
            });
        });
        return null;
    }

    /** The collection or a gift in it changed: read everything again next time. */
    public static void invalidate(long userId) {
        INSTANCES.remove(userId);
        CARDS.remove(userId);
        SofntGiftStatus.invalidate(userId);
        GENERATION.put(userId, generation(userId) + 1);
    }

    private static int generation(long userId) {
        Integer g = GENERATION.get(userId);
        return g == null ? 0 : g;
    }
}
