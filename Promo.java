package pl.kiwihub;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.List;

/** Dwa paski na górze ekranu: rotujący pasek promo oraz stałe powiadomienie. */
public class Promo {

    private final KiwiHub plugin;
    private final BossBar promo = BossBar.bossBar(Component.empty(), 1f,
            BossBar.Color.GREEN, BossBar.Overlay.NOTCHED_10);
    private final BossBar notice = BossBar.bossBar(Component.empty(), 1f,
            BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);

    private int tick = 0;
    private int index = 0;

    public Promo(KiwiHub plugin) {
        this.plugin = plugin;
        tick();
    }

    public void show(Player p) {
        p.showBossBar(promo);
        p.showBossBar(notice);
    }

    public void hide(Player p) {
        p.hideBossBar(promo);
        p.hideBossBar(notice);
    }

    /** Wywoływane co 10 ticków (0,5 s). */
    public void tick() {
        FileConfiguration cfg = plugin.getConfig();
        List<String> list = cfg.getStringList("bossbar.promo");
        if (!list.isEmpty()) {
            int total = Math.max(2, cfg.getInt("bossbar.promo-sekundy", 6) * 2);
            tick++;
            if (tick >= total) {
                tick = 0;
                index = (index + 1) % list.size();
            }
            promo.name(Util.c(list.get(index % list.size())));
            promo.progress(Math.max(0.01f, 1f - (float) tick / total));
        }
        notice.name(Util.c(cfg.getString("bossbar.powiadomienie", "")));
    }
}
