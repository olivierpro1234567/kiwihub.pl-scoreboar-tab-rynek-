package pl.kiwihub;

import java.util.UUID;

public class PlayerData {
    public final UUID uuid;
    public String name;
    public long money;
    public long vpln;
    public int points;
    public int kills;
    public int deaths;

    public PlayerData(UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name;
    }
}
