package pl.kiwihub;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.*;

public class BoardManager {

    public record Top(String name, long value) {}

    private static final int LINES = 7;

    private final KiwiHub plugin;
    private final DataManager data;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();

    private List<Top> topKills = new ArrayList<>();
    private List<Top> topMoney = new ArrayList<>();
    private Map<UUID, Integer> rankKills = new HashMap<>();
    private Map<UUID, Integer> rankMoney = new HashMap<>();

    public BoardManager(KiwiHub plugin, DataManager data) {
        this.plugin = plugin;
        this.data = data;
        refreshTops();
    }

    // ---------- scoreboard ----------

    public void create(Player p) {
        Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective obj = sb.registerNewObjective("kiwihub", Criteria.DUMMY, Util.c("&a&lKIWI&f&lHUB.PL"));
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        obj.numberFormat(NumberFormat.blank());

        for (int i = 0; i < LINES; i++) {
            Team team = sb.registerNewTeam("l" + i);
            String entry = "\u00a7" + Integer.toHexString(i);
            team.addEntry(entry);
            obj.getScore(entry).setScore(LINES - i);
        }
        p.setScoreboard(sb);
        boards.put(p.getUniqueId(), sb);
        update(p);
    }

    public void remove(Player p) {
        boards.remove(p.getUniqueId());
    }

    public void updateAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!boards.containsKey(p.getUniqueId())) create(p);
            update(p);
        }
    }

    private void update(Player p) {
        Scoreboard sb = boards.get(p.getUniqueId());
        if (sb == null) return;
        PlayerData d = data.get(p);

        var attr = p.getAttribute(Attribute.MAX_HEALTH);
        int hearts = attr == null ? 10 : (int) Math.round(attr.getValue() / 2.0);

        String[] lines = {
                "&b\u270E &fGracz: &b" + p.getName(),
                "&6\u2691 &fKlan: &6Brak",
                "&c\u2764 &fSerca: &c" + hearts,
                "&e\u231B &fCzas gry: &e" + playtime(p),
                "&a$ &fStan konta: &a" + d.money + "$",
                "&c\u2694 &fZab\u00F3jstwa: &c" + d.kills,
                "&7\u2620 &f\u015Amierci: &7" + d.deaths
        };
        for (int i = 0; i < LINES; i++) {
            Team t = sb.getTeam("l" + i);
            if (t != null) t.prefix(Util.c(lines[i]));
        }
        updateTab(p, d);
    }

    private String playtime(Player p) {
        long sec = p.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20L;
        long d = sec / 86400;
        long h = (sec % 86400) / 3600;
        long m = (sec % 3600) / 60;
        return d + "d " + h + "h " + m + "m";
    }

    // ---------- TAB ----------

    private void updateTab(Player p, PlayerData d) {
        String header = build(p, d, "tab.naglowek");
        String footer = build(p, d, "tab.stopka");
        p.sendPlayerListHeaderAndFooter(Util.c(header), Util.c(footer));
    }

    private String build(Player p, PlayerData d, String path) {
        StringJoiner sj = new StringJoiner("\n");
        for (String line : plugin.getConfig().getStringList(path)) {
            if (line.trim().equals("{top_zabojstw}")) {
                appendTop(sj, topKills, rankKills.get(d.uuid), d, false);
            } else if (line.trim().equals("{top_bogaci}")) {
                appendTop(sj, topMoney, rankMoney.get(d.uuid), d, true);
            } else {
                sj.add(fill(line, p, d));
            }
        }
        return sj.toString();
    }

    private String fill(String s, Player p, PlayerData d) {
        double[] t = Bukkit.getTPS();
        String tps = String.format(Locale.US, "%.1f %.1f %.1f",
                Math.min(20.0, t[0]), Math.min(20.0, t[1]), Math.min(20.0, t[2]));
        return s.replace("{nick}", p.getName())
                .replace("{kills}", String.valueOf(d.kills))
                .replace("{deaths}", String.valueOf(d.deaths))
                .replace("{money}", Util.money(d.money))
                .replace("{points}", String.valueOf(d.points))
                .replace("{vpln}", String.valueOf(d.vpln))
                .replace("{ping}", String.valueOf(p.getPing()))
                .replace("{online}", String.valueOf(Bukkit.getOnlinePlayers().size()))
                .replace("{visits}", String.valueOf(data.all().size()))
                .replace("{tps}", tps);
    }

    private String fmt(long value, boolean money) {
        return money ? Util.money(value) : String.valueOf(value);
    }

    private void appendTop(StringJoiner sj, List<Top> list, Integer ownRank, PlayerData d, boolean money) {
        int n = plugin.getConfig().getInt("tab-top-ilosc", 5);
        for (int i = 0; i < n; i++) {
            if (i < list.size()) {
                Top t = list.get(i);
                sj.add("&#2ED573#" + (i + 1) + " &f" + t.name() + " &#9BE87A- &f" + fmt(t.value(), money));
            } else {
                sj.add("&#2ED573#" + (i + 1) + " &7---");
            }
        }
        // własna pozycja, gdy gracza nie ma w topce
        if (ownRank != null && ownRank > n) {
            sj.add("&#2ED573↪ #" + ownRank + " &f" + d.name + " &#9BE87A- &f" + fmt(money ? d.money : d.kills, money));
        }
    }

    /** Przeliczanie topek (wywoływane co ok. 15 sekund). */
    public void refreshTops() {
        int n = plugin.getConfig().getInt("tab-top-ilosc", 5);

        List<PlayerData> byKills = new ArrayList<>(data.all());
        byKills.sort((a, b) -> Integer.compare(b.kills, a.kills));
        Map<UUID, Integer> rk = new HashMap<>();
        List<Top> tk = new ArrayList<>();
        for (int i = 0; i < byKills.size(); i++) {
            PlayerData d = byKills.get(i);
            rk.put(d.uuid, i + 1);
            if (i < n) tk.add(new Top(d.name, d.kills));
        }

        List<PlayerData> byMoney = new ArrayList<>(data.all());
        byMoney.sort((a, b) -> Long.compare(b.money, a.money));
        Map<UUID, Integer> rm = new HashMap<>();
        List<Top> tm = new ArrayList<>();
        for (int i = 0; i < byMoney.size(); i++) {
            PlayerData d = byMoney.get(i);
            rm.put(d.uuid, i + 1);
            if (i < n) tm.add(new Top(d.name, d.money));
        }

        topKills = tk;
        topMoney = tm;
        rankKills = rk;
        rankMoney = rm;
    }
}
