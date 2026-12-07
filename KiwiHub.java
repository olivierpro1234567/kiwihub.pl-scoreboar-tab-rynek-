package pl.kiwihub;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

public class KiwiHub extends JavaPlugin implements Listener, CommandExecutor {

    private DataManager data;
    private BoardManager board;
    private Market market;
    private Promo promo;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        data = new DataManager(this);
        board = new BoardManager(this, data);
        market = new Market(this, data);
        promo = new Promo(this);

        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(market, this);

        for (String cmd : new String[]{"rynek", "wystaw", "kasa", "ekonomia"}) {
            getCommand(cmd).setExecutor(this);
        }

        // scoreboard + TAB: co sekundę
        Bukkit.getScheduler().runTaskTimer(this, board::updateAll, 20L, 20L);
        // paski promo: co 0,5 sekundy
        Bukkit.getScheduler().runTaskTimer(this, promo::tick, 10L, 10L);
        for (Player online : Bukkit.getOnlinePlayers()) promo.show(online);
        // topki: co 15 sekund
        Bukkit.getScheduler().runTaskTimer(this, board::refreshTops, 300L, 300L);
        // autozapis: co 5 minut
        Bukkit.getScheduler().runTaskTimer(this, () -> { data.save(); market.save(); }, 6000L, 6000L);
    }

    @Override
    public void onDisable() {
        if (data != null) data.save();
        if (market != null) market.save();
    }

    // ---------- zdarzenia ----------

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        data.get(e.getPlayer());
        board.create(e.getPlayer());
        promo.show(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        board.remove(e.getPlayer());
        promo.hide(e.getPlayer());
        data.save();
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        PlayerData vd = data.get(victim);
        vd.deaths++;
        vd.points = Math.max(0, vd.points - getConfig().getInt("punkty-strata", 15));

        Player killer = victim.getKiller();
        if (killer != null && !killer.equals(victim)) {
            PlayerData kd = data.get(killer);
            kd.kills++;
            kd.points += getConfig().getInt("punkty-za-zabojstwo", 25);
            long reward = getConfig().getLong("nagroda-za-zabojstwo", 100);
            kd.money += reward;
            killer.sendMessage(Util.c("&aZabiłeś &f" + victim.getName() + "&a! Nagroda: &f" + Util.money(reward)));
        }
    }

    // ---------- komendy ----------

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        switch (cmd.getName().toLowerCase()) {
            case "rynek" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage("Tylko dla graczy."); return true; }
                market.open(p, false, 0, Market.Sort.NAJNOWSZE);
            }
            case "wystaw" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage("Tylko dla graczy."); return true; }
                market.sell(p, a);
            }
            case "kasa" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage("Tylko dla graczy."); return true; }
                p.sendMessage(Util.c("&aTwoje saldo: &f" + Util.money(data.get(p).money)));
            }
            case "ekonomia" -> economy(sender, a);
            default -> { }
        }
        return true;
    }

    private void economy(CommandSender s, String[] a) {
        if (!s.hasPermission("kiwihub.admin")) {
            s.sendMessage(Util.c("&cBrak uprawnień."));
            return;
        }
        if (a.length != 3) {
            s.sendMessage(Util.c("&cUżycie: &f/ekonomia <dodaj|usun|ustaw> <gracz> <kwota>"));
            return;
        }
        PlayerData d = data.byName(a[1]);
        if (d == null) {
            s.sendMessage(Util.c("&cNie znam takiego gracza (musi kiedyś wejść na serwer)."));
            return;
        }
        long amount = Util.parseAmount(a[2]);
        if (amount < 0) {
            s.sendMessage(Util.c("&cNieprawidłowa kwota."));
            return;
        }
        switch (a[0].toLowerCase()) {
            case "dodaj" -> d.money += amount;
            case "usun" -> d.money = Math.max(0, d.money - amount);
            case "ustaw" -> d.money = amount;
            default -> {
                s.sendMessage(Util.c("&cUżycie: &f/ekonomia <dodaj|usun|ustaw> <gracz> <kwota>"));
                return;
            }
        }
        s.sendMessage(Util.c("&aSaldo gracza &f" + d.name + "&a: &f" + Util.money(d.money)));
    }
}
