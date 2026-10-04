package com.observe.workspace.session;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.UnaryOperator;

public final class SessionStore {

    public interface EvictionListener {
        void onEvicted(Session session);
    }

    private final ConcurrentHashMap<String, Session> byId = new ConcurrentHashMap<>();
    private final int capacity;
    private final EvictionListener eviction;
    private final ReentrantLock evictionLock = new ReentrantLock();

    public SessionStore(int capacity, EvictionListener eviction) {
        if (capacity < 1) throw new IllegalArgumentException("capacity must be >= 1");
        this.capacity = capacity;
        this.eviction = eviction;
    }

    public Session put(Session session) {
        byId.put(session.getId(), session);
        evictToCapacity();
        return session;
    }

    public Session get(String id) {
        return byId.get(id);
    }

    public List<Session> all() {
        return byId.values().stream()
            .sorted(Comparator.comparing(Session::getLoadedAt).reversed())
            .toList();
    }

    public boolean remove(String id) {
        return byId.remove(id) != null;
    }

    public int size() {
        return byId.size();
    }

    public void update(String id, UnaryOperator<Session> mutator) {
        byId.computeIfPresent(id, (k, current) -> mutator.apply(current));
    }

    private void evictToCapacity() {
        if (byId.size() <= capacity || !evictionLock.tryLock()) return;
        try {
            while (byId.size() > capacity) {
                Session oldest = byId.values().stream()
                    .filter(Session::isDone)
                    .min(Comparator.comparing(Session::getLoadedAt))
                    .orElse(null);

                if (oldest == null || byId.remove(oldest.getId()) == null) return;
                if (eviction != null) eviction.onEvicted(oldest);
            }
        } finally {
            evictionLock.unlock();
        }
    }
}