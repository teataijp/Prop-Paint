package com.paintedprophunt.map.client;

import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.map.MapNet;

import java.util.ArrayList;
import java.util.List;

/** Receives the map catalogue; a preview appears on its card once all its slices have arrived. */
public final class MapClient {
    private MapClient() {}
    private static int version = -1;
    private static byte[][] parts = {};
    private static int[] got = {};

    public static void catalogue(MapNet.Catalogue p) {
        version = p.version(); parts = new byte[p.cards().size()][]; got = new int[parts.length];
        List<ClientState.MapCard> l = new ArrayList<>();
        for (MapNet.Card c : p.cards()) l.add(new ClientState.MapCard(c.id(), c.name(), c.description(), c.min(), c.max(), new byte[0], c.problem()));
        for (int i = 0; i < parts.length; i++) parts[i] = new byte[Math.max(0, p.cards().get(i).previewBytes())];
        ClientState.maps = List.copyOf(l);
    }

    public static void preview(MapNet.Preview p) {
        int i = p.card();
        if (p.version() != version || i < 0 || i >= parts.length || i >= ClientState.maps.size() || parts[i] == null || p.offset() != got[i] || p.offset() + p.data().length > parts[i].length) return;
        System.arraycopy(p.data(), 0, parts[i], p.offset(), p.data().length); got[i] += p.data().length;
        if (got[i] < parts[i].length) return;
        List<ClientState.MapCard> l = new ArrayList<>(ClientState.maps); ClientState.MapCard c = l.get(i);
        l.set(i, new ClientState.MapCard(c.id(), c.name(), c.description(), c.minPlayers(), c.maxPlayers(), parts[i], c.problem())); parts[i] = null;
        ClientState.maps = List.copyOf(l);
    }
}
