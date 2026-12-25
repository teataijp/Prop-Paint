package com.paintedprophunt.api;

/** Cross-module server API. Every field starts as an inert default; each module installs its own in init(). Server thread only unless stated. */
public final class Services {
    private Services() {}
    public static volatile GameService game = new GameService() {};
    public static volatile MapService maps = new MapService() {};
    public static volatile FormService forms = new FormService() {};
    public static volatile PaintService paint = new PaintService() {};
    public static volatile SeekerService seekers = new SeekerService() {};
    public static volatile RemainsService remains = new RemainsService() {};
    public static volatile ViewService view = new ViewService() {};
    public static volatile LobbyService lobby = new LobbyService() {};
}
