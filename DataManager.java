package pl.kiwihub;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class DataManager {

    private final KiwiHub plugin;
    private final File file;
    private final Map<UUID, PlayerData> map = new HashMap<>();

    public DataManager(KiwiHub plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "players.yml");
        load();
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = cfg.getConfigurationSection("players");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            ConfigurationSection s = sec.getConfigurationSection(key);
            if (s == null) continue;
            try {
                PlayerData d = new PlayerData(UUID.fromString(key), s.getString("name", "?"));
                d.money = s.getLong("money");
                d.vpln = s.getLong("vpln");
                d.points = s.getInt("points");
                d.kills = s.getInt("kills");
                d.deaths = s.getInt("deaths");
                map.put(d.uuid, d);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (PlayerData d : map.values()) {
            String p = "players." + d.uuid + ".";
            cfg.set(p + "name", d.name);
            cfg.set(p + "money", d.money);
            cfg.set(p + "vpln", d.vpln);
            cfg.set(p + "points", d.points);
            cfg.set(p + "kills", d.kills);
            cfg.set(p + "deaths", d.deaths);
        }
        try {
            plugin.getDataFolder().mkdirs();
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Nie udało się zapisać players.yml: " + e.getMessage());
        }
    }

    /** Pobiera dane gracza, tworzy je dla nowego gracza. */
    public PlayerData get(Player p) {
        PlayerData d = map.get(p.getUniqueId());
        if (d == null) {
            d = new PlayerData(p.getUniqueId(), p.getName());
            d.money = plugin.getConfig().getLong("start-kasa", 1000);
            d.points = plugin.getConfig().getInt("start-punkty", 1000);
            map.put(d.uuid, d);
        }
        d.name = p.getName();
        return d;
    }

    public PlayerData byUuid(UUID uuid) {
        return map.get(uuid);
    }

    public PlayerData byName(String name) {
        for (PlayerData d : map.values()) {
            if (d.name.equalsIgnoreCase(name)) return d;
        }
        return null;
    }

    public Collection<PlayerData> all() {
        return map.values();
    }
}
